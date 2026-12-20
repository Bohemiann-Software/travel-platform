import { api } from './client'

/** Sends a picture to the backend; the answer is the address it is kept at, such as /uploads/6f2c.jpg. */
export async function uploadPicture(file: File, scope: 'admin' | 'user' = 'admin'): Promise<string> {
  const form = new FormData()
  form.append('file', file)
  const { url } = await api.post<{ url: string }>(scope === 'admin' ? '/admin/uploads' : '/uploads', form)
  return url
}
