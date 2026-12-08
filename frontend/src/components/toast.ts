import { createContext, useContext } from 'react'

export type ToastTone = 'success' | 'error' | 'info'

export type ShowToast = (message: string, tone?: ToastTone) => void

export const ToastContext = createContext<ShowToast>(() => {})

/** Shows a short message at the bottom of the screen, such as "Added to your watchlist". */
export function useToast(): ShowToast {
  return useContext(ToastContext)
}
