export interface HelloResponse {
  message: string
}

/** Calls the backend's temporary GET /api/hello endpoint (milestone M0). */
export async function fetchHello(signal?: AbortSignal): Promise<HelloResponse> {
  const response = await fetch('/api/hello', { signal })
  if (!response.ok) {
    throw new Error(`GET /api/hello failed with HTTP ${response.status}`)
  }
  return (await response.json()) as HelloResponse
}
