output "distribution_id" {
  description = "For invalidating the cache after uploading a new frontend."
  value       = aws_cloudfront_distribution.this.id
}

output "distribution_arn" {
  value = aws_cloudfront_distribution.this.arn
}

output "domain_name" {
  description = "The cloudfront.net address."
  value       = aws_cloudfront_distribution.this.domain_name
}

output "url" {
  description = "Where people open LootDrop."
  value       = "https://${coalesce(var.domain_name, aws_cloudfront_distribution.this.domain_name)}"
}

output "bucket_name" {
  description = "Where the deploy pipeline uploads the frontend build."
  value       = aws_s3_bucket.site.bucket
}

output "bucket_arn" {
  value = aws_s3_bucket.site.arn
}
