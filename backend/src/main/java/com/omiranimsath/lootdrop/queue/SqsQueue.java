package com.omiranimsath.lootdrop.queue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;
import software.amazon.awssdk.services.sqs.model.SendMessageBatchRequestEntry;
import software.amazon.awssdk.services.sqs.model.SendMessageBatchResponse;

/** One SQS queue, found by name when the worker starts. */
public class SqsQueue {

    /** SQS accepts at most 10 messages per batch call. */
    private static final int MAX_BATCH = 10;

    private final SqsClient sqs;
    private final String name;
    private final String url;

    public SqsQueue(SqsClient sqs, String name) {
        this.sqs = sqs;
        this.name = name;
        this.url = sqs.getQueueUrl(request -> request.queueName(name)).queueUrl();
    }

    public String name() {
        return name;
    }

    public void send(String body) {
        sqs.sendMessage(request -> request.queueUrl(url).messageBody(body));
    }

    /** Sends many messages, 10 per request. */
    public void sendAll(List<String> bodies) {
        for (int start = 0; start < bodies.size(); start += MAX_BATCH) {
            List<String> chunk = bodies.subList(start, Math.min(start + MAX_BATCH, bodies.size()));
            List<SendMessageBatchRequestEntry> entries = IntStream.range(0, chunk.size())
                    .mapToObj(i -> SendMessageBatchRequestEntry.builder().id(Integer.toString(i)).messageBody(chunk.get(i)).build())
                    .toList();
            SendMessageBatchResponse response = sqs.sendMessageBatch(request -> request.queueUrl(url).entries(entries));
            if (response.hasFailed() && !response.failed().isEmpty()) {
                throw new IllegalStateException(response.failed().size() + " messages could not be sent to " + name);
            }
        }
    }

    /**
     * Waits up to {@code wait} (long polling) for up to {@code max} messages. Long polling means
     * an idle worker makes one request per 20 seconds instead of constantly asking.
     */
    public List<Message> receive(int max, Duration wait) {
        return new ArrayList<>(sqs.receiveMessage(request -> request.queueUrl(url)
                        .maxNumberOfMessages(max)
                        .waitTimeSeconds((int) wait.toSeconds())
                        .messageSystemAttributeNames(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT))
                .messages());
    }

    /** Removes a processed message. A message that isn't deleted is delivered again. */
    public void delete(Message message) {
        sqs.deleteMessage(request -> request.queueUrl(url).receiptHandle(message.receiptHandle()));
    }

    /** Makes a failed message visible again after {@code delay}, instead of the queue's default timeout. */
    public void retryLater(Message message, Duration delay) {
        sqs.changeMessageVisibility(request -> request.queueUrl(url)
                .receiptHandle(message.receiptHandle())
                .visibilityTimeout((int) delay.toSeconds()));
    }
}
