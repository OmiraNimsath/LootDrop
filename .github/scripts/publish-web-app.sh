#!/usr/bin/env bash
# Uploads the built web app to the environment's S3 bucket and makes CloudFront serve it.
#
# Usage: publish-web-app.sh <dist directory> <bucket> <distribution id>
#
# Vite names every file in assets/ after a hash of its content, so a file there never changes:
# browsers and CloudFront may keep it for a year. index.html (and the other files at the top,
# such as the favicon) keep their names, so browsers must check them every time; that is how a
# new deploy reaches people.
set -euo pipefail

dist="$1"
bucket="$2"
distribution="$3"

echo "Uploading assets"
# Old assets stay: a browser that loaded the previous index.html a minute ago still needs them.
aws s3 sync "$dist/assets" "s3://$bucket/assets" --only-show-errors \
  --cache-control "public, max-age=31536000, immutable"

echo "Uploading index.html and the other top-level files"
aws s3 sync "$dist" "s3://$bucket" --only-show-errors --delete \
  --exclude "assets/*" --cache-control "no-cache"

echo "Clearing CloudFront's cached copies"
invalidation=$(aws cloudfront create-invalidation --distribution-id "$distribution" \
  --paths "/*" --query 'Invalidation.Id' --output text)
aws cloudfront wait invalidation-completed --distribution-id "$distribution" --id "$invalidation"
echo "Done: CloudFront now serves the new web app."
