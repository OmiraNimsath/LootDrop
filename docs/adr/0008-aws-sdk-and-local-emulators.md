# 0008. The AWS SDK directly, ElasticMQ and Mailpit locally

Status: Accepted (December 2026)

## Context

The backend uses two AWS services from its code: SQS (the price-check and notification queues)
and SES (alert emails). The brief planned **Spring Cloud AWS** for both, and **LocalStack** to
emulate them on a developer's computer.

When the queues were built (December 2026):

- LootDrop runs on Spring Boot 4.2. The newest stable Spring Cloud AWS (4.2.2) was built for
  Spring Boot 4.1, an untested combination. The release made for Boot 4.2 was still a milestone
  (4.3.0-M1), not meant for production.
- LocalStack had required an account and an auth token to start its container since March 2026,
  so every developer and every CI run would need a LocalStack account and a secret.

## Decision

- Use **Amazon's AWS SDK for Java v2** directly (`sqs`, `sesv2`), with a little code of our own:
  `QueueListener` long-polls a queue, hands each message to a handler, and deletes it only after
  the handler succeeds; failures are left for SQS to deliver again, and the queue's redrive
  policy moves a message to its dead-letter queue after 5 tries.
- Locally, run **ElasticMQ** (an open-source server that speaks the SQS API) for the queues and
  **Mailpit** (an SMTP server with a web inbox) for email. Both are plain Docker images with no
  account needed.
- Choose where email goes with one setting: SMTP to Mailpit locally, SES on AWS
  (`lootdrop.notifications.mail.transport`). The code that builds the email is the same.

## Consequences

- Only stable, supported libraries; nothing waits on a Spring Cloud AWS release.
- The consumer is about a hundred lines that can be read and explained, instead of an
  annotation (`@SqsListener`) that hides how messages are received, deleted and retried.
- More code to maintain than with Spring Cloud AWS: polling, deleting, shutting down cleanly.
  The integration tests run it against ElasticMQ.
- ElasticMQ implements the parts of SQS LootDrop uses (long polling, visibility timeouts,
  dead-letter queues). It is not AWS: anything that depends on IAM, or on SQS limits, is only
  tested for real on staging.
- Local email never leaves the computer: every alert email can be read in Mailpit at
  http://localhost:18025.
- If a Spring Cloud AWS release supports the Spring Boot version in use later, switching is
  possible but not needed. The queues and messages stay the same.
