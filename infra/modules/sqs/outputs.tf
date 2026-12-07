output "name" {
  value = aws_sqs_queue.this.name
}

output "arn" {
  value = aws_sqs_queue.this.arn
}

output "dead_letter_name" {
  value = aws_sqs_queue.dead_letter.name
}

output "dead_letter_arn" {
  value = aws_sqs_queue.dead_letter.arn
}
