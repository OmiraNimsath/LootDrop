# Architecture decision records

Each record explains one decision that shapes LootDrop: what the situation was, what was
decided, and what that costs. They are short on purpose. Read them when you wonder "why is it
done this way?" before changing it.

| # | Decision | Status |
| --- | --- | --- |
| [0001](0001-no-nat-gateway.md) | ECS tasks in public subnets, no NAT gateway | Accepted |
| [0002](0002-session-cookies.md) | Server-side sessions in a cookie, not JWTs | Accepted |
| [0003](0003-change-only-price-snapshots.md) | Store a price only when it changes | Accepted |
| [0004](0004-sqs-and-transactional-outbox.md) | SQS queues, with a transactional outbox for alerts | Accepted |
| [0005](0005-one-database-instance.md) | One database instance, a schema per environment | Accepted |
| [0006](0006-cloudfront-to-load-balancer.md) | CloudFront reaches the load balancer over HTTP with a secret header | Accepted |
| [0007](0007-github-roles-and-permissions-boundaries.md) | One AWS role per pipeline job, and permissions boundaries | Accepted |
| [0008](0008-aws-sdk-and-local-emulators.md) | The AWS SDK directly, ElasticMQ and Mailpit locally | Accepted |

To add one, copy the layout of an existing record (Context, Decision, Consequences), give it
the next number, and add it to this table. A decision that is replaced keeps its record, with
its status changed to "Replaced by NNNN".
