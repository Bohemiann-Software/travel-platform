import { api } from './client'

const LONGEST_SIDE = 1600
const SMALL_ENOUGH = 400 * 1024

/**
 * A phone photo is several MB, much more than a page shows, and the room for pictures is limited: a big one is sent as
 * a smaller JPEG. A GIF may move, so it is left alone; so is a picture this browser cannot draw.
 */
async function smaller(file: File): Promise<File> {
  if (file.size <= SMALL_ENOUGH || file.type === 'image/gif') return file
  try {
    const picture = await createImageBitmap(file)
    const scale = Math.min(1, LONGEST_SIDE / Math.max(picture.width, picture.height))
    const canvas = document.createElement('canvas')
    canvas.width = Math.round(picture.width * scale)
    canvas.height = Math.round(picture.height * scale)
    const context = canvas.getContext('2d')
    if (!context) return file
    context.fillStyle = '#fff' // a JPEG has no transparent parts
    context.fillRect(0, 0, canvas.width, canvas.height)
    context.drawImage(picture, 0, 0, canvas.width, canvas.height)
    picture.close()
    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.8))
    return blob && blob.size < file.size ? new File([blob], 'picture.jpg', { type: 'image/jpeg' }) : file
  } catch {
    return file
  }
}

/** Sends a picture to the backend; the answer is the address it is kept at, such as /uploads/6f2c.jpg. */
export async function uploadPicture(file: File, scope: 'admin' | 'user' = 'admin'): Promise<string> {
  const form = new FormData()
  form.append('file', await smaller(file))
  const { url } = await api.post<{ url: string }>(scope === 'admin' ? '/admin/uploads' : '/uploads', form)
  return url
}
