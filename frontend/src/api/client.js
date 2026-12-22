let clockDelta=0
export const uniqueId=()=>Array.from(crypto.getRandomValues(new Uint8Array(16)),n=>n.toString(16).padStart(2,'0')).join('')
export const serverNow=()=>Date.now()+clockDelta
export const beijingTime=value=>Date.parse(value+'+08:00')
// Other tabs share the session cookie. Invalidate in-flight reads when the account changes.
const sessions=typeof BroadcastChannel==='function'?new BroadcastChannel('shiji-session'):null
let generation=0
if(sessions)sessions.onmessage=()=>{
  generation++;token=null
  window.dispatchEvent(new Event('session-lost'))
}
let token
export async function api(path, method = 'GET', body, signal) {
  const started=generation
  const form = body instanceof FormData
  const headers = {}
  if (method !== 'GET') headers['X-CSRF-Token'] = token
  if (body && !form) headers['Content-Type'] = 'application/json'
  const response = await fetch('/api' + path, {
    method, headers, signal, body: form ? body : JSON.stringify(body)
  }).catch(() => { throw new Error('连接失败，请检查网络后重试') })
  const result = await response.json().catch(() => ({}))
  if(started!==generation)throw new Error('账号已切换，请重新打开页面')
  if (!response.ok || !result.data) {
    const error = new Error(result.message || '服务暂不可用，请刷新后重试')
    error.code = result.code
    if(['SESSION_EXPIRED','LOGIN_REQUIRED'].includes(error.code))window.dispatchEvent(new Event('session-lost'))
    throw error
  }
  if(path==='/auth/login'||path==='/auth/logout'){
    generation++;token=null;sessions?.postMessage('changed')
  }
  if(result.serverTime)clockDelta=Date.parse(result.serverTime)-Date.now()
  if (result.data.csrfToken) token = result.data.csrfToken
  return result.data
}

export async function upload(file, purpose) {
  const form = new FormData()
  form.append('file', file)
  form.append('purpose', purpose)
  return (await api('/uploads', 'POST', form)).fileKey
}
