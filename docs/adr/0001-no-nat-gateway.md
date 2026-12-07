# 0001. ECS tasks in public subnets, no NAT gateway

Status: Accepted (December 2026)

## Context

The API and worker run as ECS Fargate tasks. They need outbound internet access:

- to AWS services: ECR (pulling the image), Secrets Manager, SQS, SES, CloudWatch;
- to the outside world: the Steam store API, Epic's free games feed and Discord webhooks.

The textbook layout puts tasks in private subnets and sends their outbound traffic through a NAT
gateway. In `ap-south-1` a NAT gateway costs about US$40 a month before any data, per
availability zone. That alone is more than the brief's whole budget (US$30 a month).

VPC endpoints can replace the NAT gateway for AWS services, but they cost about US$10 a month
each per zone, LootDrop would need around six of them, and they don't reach Steam, Epic or
Discord at all.

## Decision

- ECS tasks run in **public subnets with public IP addresses**, so they reach the internet
  directly through the VPC's internet gateway, which is free.
- Nothing can connect to a task from outside: the tasks' security group only allows port 8080,
  and only from the load balancer's security group. Public IP or not, every other inbound
  connection is dropped.
- The database stays in **private subnets** with no public IP. Only the tasks' security group
  can reach it.

## Consequences

- Saves about US$40–80 a month (one or two NAT gateways).
- Each running task holds a public IPv4 address, which AWS charges about US$3.65 a month for.
  With four tasks that is about US$15, still far less than a NAT gateway.
- The security group is now the only thing between a task and the internet, so it has to stay
  strict. Terraform owns it, and the nightly drift check reports any change made by hand.
- Outbound traffic leaves from changing IP addresses. That's fine here: Steam, Epic and Discord
  don't need to allowlist LootDrop.
- If LootDrop ever needs a fixed outbound IP address, or must keep tasks off public subnets
  for compliance, add a NAT gateway (or a small NAT instance) and move the tasks to the private
  subnets. Only the network module and the services' subnet setting change.
