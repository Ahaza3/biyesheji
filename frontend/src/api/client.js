let token
export async function api(path, method = 'GET', body) {
  const form = body instanceof FormData
  const headers = {}
  if (method !== 'GET') headers['X-CSRF-Token'] = token
  if (body && !form) headers['Content-Type'] = 'application/json'
  const response = await fetch('/api' + path, {
    method, headers, body: form ? body : JSON.stringify(body)
  }).catch(() => { throw new Error('连接失败，请检查网络后重试') })
  const result = await response.json().catch(() => ({}))
  if (!response.ok || !result.data) {
    const error = new Error(result.message || '服务暂不可用，请刷新后重试')
    error.code = result.code
    if(['SESSION_EXPIRED','LOGIN_REQUIRED'].includes(error.code))window.dispatchEvent(new Event('session-lost'))
    throw error
  }
  if (result.data.csrfToken) token = result.data.csrfToken
  return result.data
}

export async function upload(file, purpose) {
  const form = new FormData()
  form.append('file', file)
  form.append('purpose', purpose)
  return (await api('/uploads', 'POST', form)).fileKey
}
