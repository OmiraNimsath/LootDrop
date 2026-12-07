variable "name" {
  description = "Queue name; the dead-letter queue is named <name>-dlq."
  type        = string
}

variable "visibility_timeout_seconds" {
  description = "How long a received message stays hidden from other workers. Longer than the slowest handling, or a second worker would start the same message."
  type        = number
}

variable "message_retention_seconds" {
  description = "How long an unhandled message is kept."
  type        = number
  default     = 345600 # 4 days
}

variable "max_receive_count" {
  description = "Deliveries before a message moves to the dead-letter queue. application.yml (lootdrop.aws.queues.retry-delay) describes 5."
  type        = number
  default     = 5
}
