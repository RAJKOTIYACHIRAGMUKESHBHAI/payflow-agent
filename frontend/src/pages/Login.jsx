import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { googleLogin, login } from '../api.js'
import { saveAuth } from '../auth.js'
import { getApiErrorMessage } from '../errorMessage.js'

function Login(){
 const [form,setForm]=useState({email:'',password:''});const [error,setError]=useState('');const [busy,setBusy]=useState(false);const navigate=useNavigate();
 useEffect(() => {
   const clientId = import.meta.env.VITE_GOOGLE_CLIENT_ID
   if (!clientId) return
   const init = () => {
     window.google?.accounts?.id?.initialize({
       client_id: clientId,
       callback: async (response) => {
         try {
           const auth = await googleLogin({ credential: response.credential })
           saveAuth(auth)
           navigate('/dashboard')
         } catch (e) { setError(getApiErrorMessage(e)) }
       }
     })
     window.google?.accounts?.id?.renderButton(document.getElementById('google-signin'), { theme: 'outline', size: 'large', width: 320 })
   }
   if (window.google) return init()
   const script = document.createElement('script')
   script.src = 'https://accounts.google.com/gsi/client'
   script.async = true
   script.defer = true
   script.onload = init
   document.head.appendChild(script)
 }, [navigate])
 const submit=async(e)=>{e.preventDefault();setError('');setBusy(true);try{const auth=await login({...form,email:form.email.trim().toLowerCase()});saveAuth(auth);navigate('/dashboard')}catch(e){setError(getApiErrorMessage(e))}finally{setBusy(false)}}
 return <main className="auth-page"><form className="auth-card" onSubmit={submit}><h2>Sign in to PayFlow</h2>{error&&<div className="auth-error">{error}</div>}<label>Email<input required type="email" value={form.email} onChange={e=>setForm({...form,email:e.target.value})}/></label><label>Password<input required type="password" value={form.password} onChange={e=>setForm({...form,password:e.target.value})}/></label><div className="auth-actions"><Link to="/forgot-password">Forgot password?</Link></div><button className="primary-button" disabled={busy}>{busy?'Signing in...':'Sign in'}</button><div id="google-signin" className="google-signin"></div><p className="auth-link">New to PayFlow? <Link to="/register">Create an account</Link></p></form></main>
}
export default Login
