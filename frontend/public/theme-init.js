// Runs in <head> before the page is drawn, so it never flashes the wrong theme. It is a file,
// not inline, so a Content-Security-Policy can forbid inline scripts.
// Choice saved by the theme toggle: "light" or "dark"; nothing means "follow the device".
;(function () {
  var saved = null
  try {
    saved = localStorage.getItem('lootdrop-theme')
  } catch {
    // Storage blocked (private mode or settings): follow the device.
  }
  var dark = saved === 'dark' || (saved !== 'light' && window.matchMedia('(prefers-color-scheme: dark)').matches)
  document.documentElement.classList.toggle('dark', dark)
  var meta = document.querySelector('meta[name="theme-color"]')
  if (meta) meta.setAttribute('content', dark ? '#0b0b10' : '#f8f8fa')
})()
