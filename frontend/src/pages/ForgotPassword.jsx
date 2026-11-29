import { useState } from 'react'
import { Link } from 'react-router-dom'
import { forgotPassword } from '../api.js'
import { getApiErrorMessage } from '../errorMessage.js'

function ForgotPassword(){const [email,setEmail]=useState('');const [message,setMessage]=useState('');const [error,setError]=useState('');const submit=async(e)=>{e.preventDefault();setError('');try{await forgotPassword({email:email.trim().toLowerCase()});setMessage('If an account exists, password reset instructions have been sent.')}catch(e){setError(getApiErrorMessage(e))}};return <main className="auth-page"><form className="auth-card" onSubmit={submit}><h2>Forgot password</h2>{message&&<div className="auth-success">{message}</div>}{error&&<div className="auth-error">{error}</div>}<label>Email<input required type="email" value={email} onChange={e=>setEmail(e.target.value)}/></label><button className="primary-button">Send reset instructions</button><p className="auth-link"><Link to="/login">Back to login</Link></p></form></main>}
export default ForgotPassword
