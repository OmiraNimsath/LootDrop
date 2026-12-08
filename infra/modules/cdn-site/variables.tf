variable "name" {
  description = "Prefix for the bucket, distribution parts and policies, such as lootdrop-staging."
  type        = string
}

variable "api_origin_domain_name" {
  description = "The load balancer's DNS name."
  type        = string
}

variable "origin_verify_secret" {
  description = "Sent to the load balancer in X-Origin-Verify; only requests with it are forwarded."
  type        = string
  sensitive   = true
}

variable "domain_name" {
  description = "A custom domain such as lootdrop.example.com, or null to use the cloudfront.net address."
  type        = string
  default     = null
}

variable "certificate_arn" {
  description = "ACM certificate in us-east-1 for domain_name. Required when domain_name is set."
  type        = string
  default     = null

  validation {
    condition     = var.certificate_arn == null || can(regex("^arn:aws:acm:us-east-1:", var.certificate_arn))
    error_message = "CloudFront only accepts ACM certificates from us-east-1."
  }
}

variable "price_class" {
  description = "PriceClass_200 includes edge locations in India, nearest to Sri Lanka."
  type        = string
  default     = "PriceClass_200"
}
