import { useState } from 'react'
import { ApiError } from '../../api/client'
import { ConfirmDialog, ErrorMessage } from '../../components'

interface Action {
  label: string
  message: string
  run: () => Promise<unknown>
}

export function useAdminAction(onSuccess: () => void) {
  const [action, confirm] = useState<Action | null>(null)
  const [pending, setPending] = useState(false)
  const [error, setError] = useState('')
  async function submit() {
    if (!action || pending) return
    setPending(true)
    setError('')
    try {
      await action.run()
      onSuccess()
    } catch (cause) {
      setError(cause instanceof ApiError ? cause.message : 'The change could not be saved.')
    } finally {
      setPending(false)
      confirm(null)
    }
  }
  const dialog = (
    <>
      {error && <ErrorMessage message={error} />}
      {action && (
        <ConfirmDialog
          open
          title={action.label}
          message={action.message}
          confirmLabel={action.label}
          loading={pending}
          onConfirm={submit}
          onClose={() => {
            if (!pending) confirm(null)
          }}
        />
      )}
    </>
  )
  return { confirm, dialog }
}
