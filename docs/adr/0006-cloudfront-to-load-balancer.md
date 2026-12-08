# 0006. CloudFront reaches the load balancer over HTTP with a secret header

Status: Accepted (December 2026)

## Context

Each environment has its own CloudFront distribution. It serves the web app from S3 and forwards
`/api/*` to the API through **one load balancer shared by both environments**: a second load
balancer would add about US$19 a month.

The brief planned **host-based rules** on that load balancer (`lootdrop.example.com` goes to
production, `staging.lootdrop.example.com` to staging) and HTTPS all the way. Both need a
domain, and there isn't one yet:

- CloudFront sends the load balancer's own address (`...elb.amazonaws.com`) as the host, the
  same for both environments, so a host rule can't tell them apart.
- An HTTPS listener needs a certificate for a name we control. AWS won't issue one for the load
  balancer's `elb.amazonaws.com` name.

The load balancer also has to be reachable from CloudFront, which means from the internet. So
something has to stop people from calling it directly and skipping CloudFront.

## Decision

- CloudFront connects to the load balancer over **HTTP on port 80**.
- Each environment's CloudFront adds a header, `X-Origin-Verify`, holding a random secret made by
  Terraform for that environment. Each environment has a listener rule that forwards a request to
  its API only when that header matches its secret. Anything else gets **403** from the
  listener's default action.
- The load balancer's security group allows port 80 only from **CloudFront's origin-facing IP
  ranges** (the AWS managed prefix list `com.amazonaws.global.cloudfront.origin-facing`).
- Browsers always use HTTPS to CloudFront (it redirects HTTP). On AWS the app marks the session
  and CSRF cookies `Secure` even though requests reach it over HTTP (`application-aws.yml`), and
  reads the visitor's IP address from CloudFront's `CloudFront-Viewer-Address` header, which
  only CloudFront can set because only CloudFront gets through.

## Consequences

- One load balancer for both environments, and it works on the `cloudfront.net` addresses, with
  no domain needed.
- Direct calls to the load balancer get 403. Calls from another CloudFront distribution (someone
  else's) also get 403, because they don't know the secret.
- **The hop from CloudFront to the load balancer is not encrypted.** It travels between AWS's
  edge and the load balancer, mostly on AWS's network, but session cookies and passwords cross
  it in plain HTTP. That's the main trade-off, and it's accepted only for a portfolio demo with
  test accounts.
- The secret is in the Terraform state and the CloudFront configuration. Anyone who can read
  either can call the load balancer directly. Rotating it is a Terraform change.
- **When there is a domain**, close the gap: add an HTTPS listener with an ACM certificate for
  an origin name (for example `origin.lootdrop.example.com`), point CloudFront at it with
  HTTPS only, and keep the secret header as a second check. Alternatively, CloudFront VPC
  origins can reach a load balancer that isn't public at all.
