import { useEffect, useRef, type ReactNode } from 'react'

/**
 * Accessible dialog. The platform never uses window.alert / window.confirm,
 * so every confirmation goes through this component (or ConfirmDialog).
 * Escape closes it and focus moves into the dialog when it opens.
 */
export function Modal({
  open,
  title,
  onClose,
  footer,
  children,
}: {
  open: boolean
  title: string
  onClose: () => void
  footer?: ReactNode
  children?: ReactNode
}) {
  const dialogRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!open) return
    dialogRef.current?.focus()
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose()
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [open, onClose])

  if (!open) return null

  return (
    <div
      className="modal-backdrop"
      onClick={(event) => {
        if (event.target === event.currentTarget) onClose()
      }}
    >
      <div
        className="modal"
        role="dialog"
        aria-modal="true"
        aria-label={title}
        tabIndex={-1}
        ref={dialogRef}
      >
        <h2>{title}</h2>
        {children}
        {footer ? <div className="modal__footer">{footer}</div> : null}
      </div>
    </div>
  )
}
