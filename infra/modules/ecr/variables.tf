variable "name" {
  description = "Repository name."
  type        = string
}

variable "images_to_keep" {
  description = "How many images to keep for rollbacks; older ones are deleted."
  type        = number
  default     = 30
}
