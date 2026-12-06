import { useCallback, useEffect, useState } from 'react'

// Light or dark: follows the device until the person picks one with the toggle, which is saved.
// public/theme-init.js applies the same rule before the first paint.

export type Theme = 'light' | 'dark'

const STORAGE_KEY = 'lootdrop-theme'
const THEME_COLOR: Record<Theme, string> = { light: '#f8f8fa', dark: '#0b0b10' }
const DEVICE_DARK = '(prefers-color-scheme: dark)'

function savedTheme(): Theme | null {
  try {
    const value = localStorage.getItem(STORAGE_KEY)
    return value === 'light' || value === 'dark' ? value : null
  } catch {
    return null
  }
}

function deviceTheme(): Theme {
  return window.matchMedia?.(DEVICE_DARK).matches ? 'dark' : 'light'
}

export function applyTheme(theme: Theme): void {
  document.documentElement.classList.toggle('dark', theme === 'dark')
  // The browser's own bar (on phones) matches the page.
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', THEME_COLOR[theme])
}

export function useTheme(): [Theme, () => void] {
  const [theme, setTheme] = useState<Theme>(() => savedTheme() ?? deviceTheme())

  useEffect(() => {
    applyTheme(theme)
  }, [theme])

  // Without a saved choice, follow the device when it switches (for example at sunset).
  useEffect(() => {
    const media = window.matchMedia?.(DEVICE_DARK)
    if (media === undefined) return
    const follow = () => {
      if (savedTheme() === null) setTheme(media.matches ? 'dark' : 'light')
    }
    media.addEventListener('change', follow)
    return () => media.removeEventListener('change', follow)
  }, [])

  const toggle = useCallback(() => {
    setTheme((current) => {
      const next: Theme = current === 'dark' ? 'light' : 'dark'
      try {
        localStorage.setItem(STORAGE_KEY, next)
      } catch {
        // Not saved, but still switched for this visit.
      }
      return next
    })
  }, [])

  return [theme, toggle]
}
