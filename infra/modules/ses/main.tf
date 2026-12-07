# Who LootDrop may send email as, and (while in the SES sandbox) to.
#
# A new AWS account's SES is in the "sandbox": it only sends to addresses that were verified,
# at most 200 a day. That is enough for a demo. Leaving it needs a support request to AWS
# (see docs/runbook.md), which is a person's decision, not Terraform's.
#
# - Without a domain: the sender is one email address. AWS emails it a link; click it once.
# - With a domain: SES checks the domain through three DKIM DNS records (output dkim_records),
#   which must be added at the DNS provider (Cloudflare). Mail is then signed for the domain.
#
# In the sandbox every recipient must be verified the same way (verified_recipients).

resource "aws_sesv2_email_identity" "domain" {
  count          = var.domain_name == null ? 0 : 1
  email_identity = var.domain_name
}

resource "aws_sesv2_email_identity" "sender" {
  count          = var.domain_name == null ? 1 : 0
  email_identity = var.sender_email
}

resource "aws_sesv2_email_identity" "recipient" {
  for_each       = toset(var.verified_recipients)
  email_identity = each.value
}
