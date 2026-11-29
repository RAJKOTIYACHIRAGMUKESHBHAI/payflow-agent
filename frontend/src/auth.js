export function getStoredAuth(){
  const token=localStorage.getItem('payflow_token')
  try { return {token,user:JSON.parse(localStorage.getItem('payflow_user')||'null')} } catch { return {token,user:null} }
}
export function saveAuth(auth){
  if(auth?.token) localStorage.setItem('payflow_token',auth.token)
  if(auth?.user) localStorage.setItem('payflow_user',JSON.stringify(auth.user))
}
export function clearAuth(){ localStorage.removeItem('payflow_token'); localStorage.removeItem('payflow_user') }
export function isAuthenticated(){ return Boolean(localStorage.getItem('payflow_token')) }
