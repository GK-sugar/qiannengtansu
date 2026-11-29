import request from './request'

/** 通过后端 /api/v1/files/{id}/download 下载真实文件（带 JWT，浏览器另存） */
export async function downloadFileById(fileId: number, name?: string) {
  const blob = (await request.get(`/v1/files/${fileId}/download`, { responseType: 'blob' })) as unknown as Blob
  saveBlob(blob, name || `file-${fileId}`)
}

/** 本地生成内容直接另存（CSV/HTML 等） */
export function saveBlob(blob: Blob, name: string) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = name
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(url), 2000)
}
