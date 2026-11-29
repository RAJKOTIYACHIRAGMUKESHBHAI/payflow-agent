const API_BASE_URL = import.meta.env.PROD ? 'https://payflow-agent-api.onrender.com' : 'http://localhost:8080';

async function toPayload(response) {
  if (response.status === 204) return null

  const contentType = response.headers.get('content-type') || ''
  if (contentType.includes('application/json')) {
    return response.json()
  }

  const text = await response.text()
  return text ? { message: text } : null
}

function toApiError(status, payload) {
  const fallback = `Request failed with status ${status}`

  if (!payload) {
    return { status, message: fallback, details: null }
  }

  if (typeof payload === 'string') {
    return { status, message: payload, details: null }
  }

  const message =
    payload?.message ||
    payload?.data?.message ||
    payload?.error?.message ||
    payload?.error_description ||
    payload?.detail ||
    payload?.error ||
    payload?.title ||
    fallback

  return { status, message, details: payload }
}

export async function apiFetch(path, options = {}) {
  const { method = 'GET', body, headers = {}, ...rest } = options

  const requestHeaders = {
    Accept: 'application/json',
    ...headers,
  }
  const token = localStorage.getItem('payflow_token')
  if (token) requestHeaders.Authorization = `Bearer ${token}`

  let requestBody
  if (body !== undefined && body !== null) {
    requestHeaders['Content-Type'] = 'application/json'
    requestBody = JSON.stringify(body)
  }

  const response = await fetch(`${API_BASE_URL}${path}`, {
    method,
    headers: requestHeaders,
    body: requestBody,
    ...rest,
  })

  const payload = await toPayload(response)

  if (!response.ok) {
    throw toApiError(response.status, payload)
  }

  return payload
}

export function getDashboardSummary(currency) {
  const params = new URLSearchParams()
  if (currency) params.set('currency', currency)
  const query = params.toString()
  return apiFetch(`/api/dashboard/summary${query ? `?${query}` : ''}`)
}

export function getClients() {
  return apiFetch('/api/clients')
}

export function createClient(payload) {
  return apiFetch('/api/clients', {
    method: 'POST',
    body: payload,
  })
}

export function updateClient(id, payload) {
  return apiFetch(`/api/clients/${id}`, {
    method: 'PUT',
    body: payload,
  })
}

export function getInvoices() {
  return apiFetch('/api/invoices')
}

export function getInvoiceById(id) {
  return apiFetch(`/api/invoices/${id}`)
}

export function createInvoice(payload) {
  return apiFetch('/api/invoices', {
    method: 'POST',
    body: payload,
  })
}

export function draftInvoice(prompt) {
  return apiFetch('/api/agent/draft-invoice', {
    method: 'POST',
    body: { prompt },
  })
}

export function approveDraft(draftPayload) {
  return apiFetch('/api/agent/approve-draft', {
    method: 'POST',
    body: draftPayload,
  })
}

export function analyzePortfolio() {
  return apiFetch('/api/agent/analyze')
}

export function sendReminder(payload) {
  return apiFetch('/api/agent/send-reminder', {
    method: 'POST',
    body: payload,
  })
}

export function getMerchantSettings() {
  return apiFetch('/api/merchant/settings')
}

export function updateMerchantSettings(payload) {
  return apiFetch('/api/merchant/settings', {
    method: 'PUT',
    body: payload,
  })
}

export function getAuditLogs() {
  return apiFetch('/api/audit-logs')
}

export function register(payload) { return apiFetch('/api/auth/register', { method: 'POST', body: payload }) }
export function verifyEmail(payload) { return apiFetch('/api/auth/verify-email', { method: 'POST', body: payload }) }
export function resendOtp(payload) { return apiFetch('/api/auth/resend-otp', { method: 'POST', body: payload }) }
export function login(payload) { return apiFetch('/api/auth/login', { method: 'POST', body: payload }) }
export function googleLogin(payload) { return apiFetch('/api/auth/google', { method: 'POST', body: payload }) }
export function forgotPassword(payload) { return apiFetch('/api/auth/forgot-password', { method: 'POST', body: payload }) }
export function resetPassword(payload) { return apiFetch('/api/auth/reset-password', { method: 'POST', body: payload }) }

export function getSubscription() {
  return apiFetch('/api/subscription')
}

export function upgradeSubscription(planType) {
  return apiFetch('/api/subscription/upgrade', {
    method: 'POST',
    body: { planType },
  })
}

export async function downloadInvoicePdf(id, invoiceNumber) {
  const token = localStorage.getItem('payflow_token')
  const response = await fetch(`${API_BASE_URL}/api/invoices/${id}/pdf`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  if (!response.ok) {
    throw new Error(`Failed to download PDF (status ${response.status})`)
  }
  const blob = await response.blob()
  const url = window.URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `${invoiceNumber || `invoice-${id}`}.pdf`
  document.body.appendChild(link)
  link.click()
  link.remove()
  window.URL.revokeObjectURL(url)
}

export function runAutoReminders() {
  return apiFetch('/api/agent/auto-reminders/run', {
    method: 'POST',
  })
}

export function createRazorpaySubscriptionOrder(planType) {
  return apiFetch('/api/subscription/razorpay/order', {
    method: 'POST',
    body: { planType },
  })
}

export function verifyRazorpaySubscriptionPayment(payload) {
  return apiFetch('/api/subscription/razorpay/verify', {
    method: 'POST',
    body: payload,
  })
}

export async function downloadGstr1CsvExport() {
  const token = localStorage.getItem('payflow_token')
  const response = await fetch(`${API_BASE_URL}/api/invoices/export/gstr1.csv`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  if (!response.ok) {
    let errMsg = `Failed to export GSTR-1 CSV (status ${response.status})`
    try {
      const data = await response.json()
      if (data?.message) errMsg = data.message
    } catch (_) {}
    throw new Error(errMsg)
  }
  const blob = await response.blob()
  const url = window.URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `payflow-gstr1-export-${new Date().toISOString().slice(0, 10)}.csv`
  document.body.appendChild(link)
  link.click()
  link.remove()
  window.URL.revokeObjectURL(url)
}

export function getTeamWorkspace() {
  return apiFetch('/api/team')
}

export function inviteTeamMember(payload) {
  return apiFetch('/api/team/invite', {
    method: 'POST',
    body: payload,
  })
}

export function removeTeamMember(memberId) {
  return apiFetch(`/api/team/members/${memberId}`, {
    method: 'DELETE',
  })
}

export function leaveTeamWorkspace() {
  return apiFetch('/api/team/leave', {
    method: 'POST',
  })
}
export function resendTeamInvite(inviteId) {
  return apiFetch(`/api/team/invitations/${inviteId}/resend`, {
    method: 'POST',
  })
}

export function cancelTeamInvite(inviteId) {
  return apiFetch(`/api/team/invitations/${inviteId}`, {
    method: 'DELETE',
  })
}