# tflint finds mistakes that `terraform validate` can't, such as an unused variable, a missing
# version constraint, or an instance type AWS doesn't have. CI runs it on every pull request
# that touches infra/:
#
#   tflint --init                                   # once: downloads the AWS plugin
#   tflint --recursive --config "$PWD/.tflint.hcl"  # from infra/

config {
  # Also check the values the stacks pass into the modules in infra/modules.
  call_module_type = "local"
}

plugin "terraform" {
  enabled = true
  preset  = "recommended"
}

plugin "aws" {
  enabled = true
  version = "0.50.0"
  source  = "github.com/terraform-linters/tflint-ruleset-aws"
}
