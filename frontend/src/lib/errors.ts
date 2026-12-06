import { ApiError } from '../api/client.ts'

/** The message for an error: the backend's own words when it sent some. */
export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) return error.message
  return 'Something went wrong. Try again in a moment.'
}

/** Field errors from a VALIDATION_FAILED answer, by field name, for showing next to each input. */
export function fieldErrors(error: unknown): Record<string, string> {
  if (!(error instanceof ApiError)) return {}
  return Object.fromEntries(error.fieldErrors.map((item) => [item.field, item.message]))
}
