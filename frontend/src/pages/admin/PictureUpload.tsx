import { useRef, useState } from 'react'
import { uploadPicture } from '../../api/uploads'
import { useToast } from '../../components'

/** A button that picks a picture, sends it to the backend and gives back the address it is kept at. */
export function PictureUpload({
  label = 'Upload a picture',
  scope = 'admin',
  onUploaded,
  onBusyChange,
}: {
  label?: string
  scope?: 'admin' | 'user'
  onUploaded: (url: string) => void
  onBusyChange?: (busy: boolean) => void
}) {
  const input = useRef<HTMLInputElement | null>(null)
  const [busy, setBusy] = useState(false)
  const { showToast } = useToast()

  const pick = async (file: File | undefined) => {
    if (!file) return
    setBusy(true)
    onBusyChange?.(true)
    try {
      onUploaded(await uploadPicture(file, scope))
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'The picture could not be uploaded.', 'error')
    } finally {
      setBusy(false)
      onBusyChange?.(false)
      if (input.current) input.current.value = ''
    }
  }

  return (
    <>
      <input
        ref={input}
        type="file"
        accept="image/jpeg,image/png,image/webp,image/gif"
        hidden
        aria-label={label}
        onChange={(event) => void pick(event.target.files?.[0])}
      />
      <button type="button" className="btn btn--secondary btn--sm" disabled={busy} onClick={() => input.current?.click()}>
        {busy ? 'Uploading…' : label}
      </button>
    </>
  )
}
