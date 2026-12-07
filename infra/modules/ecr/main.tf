# The registry for LootDrop's one Docker image. Staging and production run the same image,
# tagged with the Git commit it was built from, so production runs exactly what staging tested.

resource "aws_ecr_repository" "this" {
  name = var.name

  # A tag can never be pointed at another image, so "the image for commit abc123" always means
  # the same bytes, and rolling back to a tag really rolls back.
  image_tag_mutability = "IMMUTABLE"

  image_scanning_configuration {
    scan_on_push = true
  }

  encryption_configuration {
    encryption_type = "AES256"
  }
}

# Storage costs money and old images are only needed for rollbacks, so keep the newest ones.
resource "aws_ecr_lifecycle_policy" "this" {
  repository = aws_ecr_repository.this.name

  policy = jsonencode({
    rules = [{
      rulePriority = 1
      description  = "Keep the newest ${var.images_to_keep} images"
      selection = {
        tagStatus   = "any"
        countType   = "imageCountMoreThan"
        countNumber = var.images_to_keep
      }
      action = { type = "expire" }
    }]
  })
}
