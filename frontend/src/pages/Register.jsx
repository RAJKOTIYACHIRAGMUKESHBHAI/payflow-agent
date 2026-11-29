import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { register } from '../api.js'
import { getApiErrorMessage } from '../errorMessage.js'

function Register(){
 const [form,setForm]=useState({name:'',email:'',password:'',confirmPassword:''}); const [error,setError]=useState(''); const [busy,setBusy]=useState(false); const navigate=useNavigate()
 const submit=async(e)=>{e.preventDefault();setError(''); if(form.password!==form.confirmPassword)return setError('Passwords do not match'); if(!/[A-Z]/.test(form.password)||!/[a-z]/.test(form.password)||!/[0-9]/.test(form.password)||form.password.length<8)return setError('Password must be 8+ characters with uppercase, lowercase, and a number'); setBusy(true);try{await register({...form,email:form.email.trim().toLowerCase()});navigate('/verify-email',{state:{email:form.email.trim().toLowerCase()}})}catch(e){setError(getApiErrorMessage(e))}finally{setBusy(false)}}
 return <main className="auth-page"><form className="auth-card" onSubmit={submit}><h2>Create your PayFlow account</h2>{error&&<div className="auth-error">{error}</div>}<label>Name<input required value={form.name} onChange={e=>setForm({...form,name:e.target.value})}/></label><label>Email<input required type="email" value={form.email} onChange={e=>setForm({...form,email:e.target.value})}/></label><label>Password<input required type="password" value={form.password} onChange={e=>setForm({...form,password:e.target.value})}/></label><label>Confirm password<input required type="password" value={form.confirmPassword} onChange={e=>setForm({...form,confirmPassword:e.target.value})}/></label><button className="primary-button" disabled={busy}>{busy?'Creating account...':'Create account'}</button><p className="auth-link">Already have an account? <Link to="/login">Sign in</Link></p></form></main>
}
export default Register
