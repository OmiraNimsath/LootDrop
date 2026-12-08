output "identity_arns" {
  description = "Identities the app may send as; the task role's ses:SendEmail permission names them."
  value = concat(
    aws_sesv2_email_identity.domain[*].arn,
    aws_sesv2_email_identity.sender[*].arn,
    [for identity in aws_sesv2_email_identity.recipient : identity.arn],
  )
}

output "dkim_records" {
  description = "CNAME records to add at the DNS provider when sending from a domain (DNS only, not proxied)."
  value = var.domain_name == null ? [] : [
    for token in aws_sesv2_email_identity.domain[0].dkim_signing_attributes[0].tokens : {
      name  = "${token}._domainkey.${var.domain_name}"
      type  = "CNAME"
      value = "${token}.dkim.amazonses.com"
    }
  ]
}
