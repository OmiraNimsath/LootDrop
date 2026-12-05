// Adds DOM matchers such as toBeInTheDocument() to Vitest's expect().
import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach } from 'vitest'

// Unmount rendered components after each test so tests don't affect each other.
afterEach(() => {
  cleanup()
})
