# Copy each into the GitHub repository variable of the same name (see infra/README.md,
# "2. Connect GitHub"). None of them is secret: a role can only be assumed by a workflow that
# its trust policy names, whoever knows its ARN.

output "TF_STATE_BUCKET" {
  value = aws_s3_bucket.state.bucket
}

output "AWS_PLAN_ROLE_ARN" {
  value = aws_iam_role.plan.arn
}

output "AWS_BUILD_ROLE_ARN" {
  value = aws_iam_role.build.arn
}

output "AWS_STAGING_ROLE_ARN" {
  value = aws_iam_role.deploy["staging"].arn
}

output "AWS_PRODUCTION_ROLE_ARN" {
  value = aws_iam_role.deploy["production"].arn
}
