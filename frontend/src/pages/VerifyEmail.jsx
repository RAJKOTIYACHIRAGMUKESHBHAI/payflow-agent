import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { resendOtp, verifyEmail } from '../api.js'
import { getApiErrorMessage } from '../errorMessage.js'

function VerifyEmail(){
 const location=useLocation(); const navigate=useNavigate(); const [email,setEmail]=useState(location.state?.email||''); const [otp,setOtp]=useState(''); const [message,setMessage]=useState(''); const [error,setError]=useState(''); const [cooldown,setCooldown]=useState(0)
 useEffect(()=>{if(!cooldown)return;const id=setInterval(()=>setCooldown(v=>v>0?v-1:0),1000);return()=>clearInterval(id)},[cooldown])
 const verify=async(e)=>{e.preventDefault();setError('');setMessage('');try{await verifyEmail({email:email.trim().toLowerCase(),otp});setMessage('Email verified. Redirecting to login...');setTimeout(()=>navigate('/login'),900)}catch(e){setError(getApiErrorMessage(e))}}
 const resend=async()=>{setError('');setMessage('');try{await resendOtp({email:email.trim().toLowerCase()});setCooldown(60);setMessage('A new code was sent.')}catch(e){setError(getApiErrorMessage(e))}}
 return <main className="auth-page"><form className="auth-card" onSubmit={verify}><h2>Verify your email</h2><p>Enter the 6-digit code sent to your email.</p>{message&&<div className="auth-success">{message}</div>}{error&&<div className="auth-error">{error}</div>}<label>Email<input required type="email" value={email} onChange={e=>setEmail(e.target.value)}/></label><label>Verification code<input required inputMode="numeric" pattern="[0-9]{6}" maxLength="6" value={otp} onChange={e=>setOtp(e.target.value.replace(/\D/g,''))}/></label><button className="primary-button">Verify email</button><button type="button" className="secondary-button" disabled={cooldown>0} onClick={resend}>{cooldown?`Resend in ${cooldown}s`:'Resend code'}</button><p className="auth-link"><Link to="/login">Back to login</Link></p></form></main>
}
export default VerifyEmail
