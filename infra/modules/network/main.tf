# A VPC across two availability zones, with no NAT gateway (see docs/adr, "no NAT").
#
# - Public subnets hold the load balancer and the ECS tasks. Tasks get public IPs, so they reach
#   Steam, Epic, Discord and AWS APIs directly, through the internet gateway. Nothing can reach
#   them from outside: their security group only lets the load balancer in.
# - Private subnets hold the database. They have no route to the internet at all.
#
# A NAT gateway would let tasks live in private subnets too, but costs about US$35 a month
# before any traffic, more than the rest of LootDrop together.

data "aws_availability_zones" "available" {
  state = "available"
}

locals {
  zones = slice(data.aws_availability_zones.available.names, 0, 2)
}

resource "aws_vpc" "this" {
  cidr_block           = var.cidr_block
  enable_dns_support   = true
  enable_dns_hostnames = true

  tags = { Name = var.name }
}

resource "aws_internet_gateway" "this" {
  vpc_id = aws_vpc.this.id

  tags = { Name = var.name }
}

resource "aws_subnet" "public" {
  count = length(local.zones)

  vpc_id                  = aws_vpc.this.id
  availability_zone       = local.zones[count.index]
  cidr_block              = cidrsubnet(var.cidr_block, 8, count.index) # 10.40.0.0/24, 10.40.1.0/24
  map_public_ip_on_launch = true

  tags = { Name = "${var.name}-public-${local.zones[count.index]}" }
}

resource "aws_subnet" "private" {
  count = length(local.zones)

  vpc_id            = aws_vpc.this.id
  availability_zone = local.zones[count.index]
  cidr_block        = cidrsubnet(var.cidr_block, 8, 10 + count.index) # 10.40.10.0/24, 10.40.11.0/24

  tags = { Name = "${var.name}-private-${local.zones[count.index]}" }
}

resource "aws_route_table" "public" {
  vpc_id = aws_vpc.this.id

  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.this.id
  }

  tags = { Name = "${var.name}-public" }
}

resource "aws_route_table_association" "public" {
  count = length(aws_subnet.public)

  subnet_id      = aws_subnet.public[count.index].id
  route_table_id = aws_route_table.public.id
}

# Private subnets keep the VPC's main route table, which only routes inside the VPC.
