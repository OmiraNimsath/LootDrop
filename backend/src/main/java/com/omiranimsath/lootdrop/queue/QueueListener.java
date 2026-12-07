package com.omiranimsath.lootdrop.queue;

import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.SmartLifecycle;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;

/**
 * Reads one queue for as long as the worker runs, on its own virtual thread, and hands each
 * message to a {@link MessageHandler}.
 *
 * <p>Delivery is "at least once": a message is deleted only after the handler succeeds. If the
 * handler throws, or the worker dies mid-way, SQS delivers the message again. After the queue's
 * maximum number of deliveries it moves to the dead-letter queue, so one bad message can't block
 * the queue forever. Handlers must therefore be idempotent: processing a message twice must
 * have the same effect as processing it once.
 */
public class QueueListener implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(QueueListener.class);
    private static final Duration LONG_POLL = Duration.ofSeconds(20);
    private static final Duration PAUSE_AFTER_ERROR = Duration.ofSeconds(5);

    private final SqsQueue queue;
    private final MessageHandler handler;
    private final Duration retryDelay;
    private volatile boolean running;
    private @Nullable Thread thread;

    public QueueListener(SqsQueue queue, MessageHandler handler, Duration retryDelay) {
        this.queue = queue;
        this.handler = handler;
        this.retryDelay = retryDelay;
    }

    @Override
    public void start() {
        running = true;
        thread = Thread.ofVirtual().name("queue-" + queue.name()).start(this::pollUntilStopped);
        log.info("Listening to queue {}", queue.name());
    }

    @Override
    public void stop() {
        running = false;
        Thread current = thread;
        if (current != null) {
            current.interrupt(); // ends a long poll that is waiting for messages
            try {
                current.join(Duration.ofSeconds(30));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private void pollUntilStopped() {
        while (running) {
            try {
                List<Message> messages = queue.receive(10, LONG_POLL);
                for (Message message : messages) {
                    process(message);
                }
            } catch (RuntimeException e) {
                if (!running) {
                    return; // the receive was interrupted by stop()
                }
                log.warn("Could not read queue {}; trying again in {}", queue.name(), PAUSE_AFTER_ERROR, e);
                sleep(PAUSE_AFTER_ERROR);
            }
        }
    }

    private void process(Message message) {
        // Every log line written while handling this message carries its ID and queue (in the
        // JSON logs on AWS), so one message's story can be followed across retries.
        MDC.put("messageId", message.messageId());
        MDC.put("queue", queue.name());
        try {
            handler.handle(message.body());
            queue.delete(message);
        } catch (Exception e) {
            String deliveries = message.attributes().get(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT);
            log.warn("Message {} on {} failed (delivery {}); it will be delivered again in {}",
                    message.messageId(), queue.name(), deliveries, retryDelay, e);
            try {
                queue.retryLater(message, retryDelay);
            } catch (RuntimeException ignored) {
                // The queue's own visibility timeout brings it back anyway.
            }
        } finally {
            MDC.remove("messageId");
            MDC.remove("queue");
        }
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
