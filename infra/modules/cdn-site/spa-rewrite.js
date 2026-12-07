// Runs at the CloudFront edge on every request for the frontend (not for /api/*).
//
// The React app has pages such as /watchlist and /games/42, but S3 only holds index.html and the
// files it loads. A path without a file extension is a page, so CloudFront serves index.html and
// the app's router shows the right page in the browser. Paths with an extension (/assets/app.js,
// /favicon.svg) are files and are served as they are.
function handler(event) {
  var request = event.request;
  var lastSegment = request.uri.substring(request.uri.lastIndexOf('/') + 1);
  if (lastSegment.indexOf('.') === -1) {
    request.uri = '/index.html';
  }
  return request;
}
