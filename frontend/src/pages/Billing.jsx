import { useEffect, useState } from 'react'
import {
  createRazorpaySubscriptionOrder,
  getSubscription,
  upgradeSubscription,
  verifyRazorpaySubscriptionPayment,
} from '../api.js'

const PLANS = [
  {
    id: 'FREE',
    name: 'Starter (Free)',
    price: '₹0 / month',
    subtitle: 'For solo freelancers getting started',
    features: [
      'Up to 5 invoices per month',
      '10 AI Agent invoice drafts / month',
      'Manual email payment reminders',
      'PayPal Sandbox / Standard Checkout',
    ],
  },
  {
    id: 'PRO',
    name: 'Pro',
    price: '₹499 / month',
    subtitle: 'For active freelancers & consultants',
    popular: true,
    features: [
      'Unlimited invoices & clients',
      'Unlimited AI Agent drafting & recovery analysis',
      'Custom PDF branding, logo & GSTIN (no watermark)',
      'Auto-scheduled email reminders & webhook sync',
    ],
  },
  {
    id: 'AGENCY',
    name: 'Agency',
    price: '₹1,499 / month',
    subtitle: 'For agencies & growing teams',
    features: [
      'Everything in Pro',
      'Multi-user team access (up to 5 seats)',
      'Client payment portal & recurring retainers',
      'One-click GSTR-1 / CA export reports',
    ],
  },
]

function Billing() {
  const [sub, setSub] = useState(null)
  const [loading, setLoading] = useState(true)
  const [switching, setSwitching] = useState('')
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')

  const loadSubscription = async () => {
    try {
      setLoading(true)
      const data = await getSubscription()
      setSub(data)
    } catch (err) {
      setError(err?.message || 'Failed to load subscription details')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadSubscription()
  }, [])

  const handleSelectPlan = async (planId) => {
    setError('')
    setSuccess('')

    // Downgrade to FREE does not require payment
    if (planId === 'FREE') {
      try {
        setSwitching('FREE')
        const updated = await upgradeSubscription('FREE')
        setSub(updated)
        setSuccess('Switched back to Starter (Free) plan.')
      } catch (err) {
        setError(err?.message || 'Could not downgrade subscription plan')
      } finally {
        setSwitching('')
      }
      return
    }

    // Paid tiers (PRO / AGENCY) launch Razorpay Checkout
    if (!window.Razorpay) {
      setError('Razorpay Checkout SDK failed to load. Please refresh the page and try again.')
      return
    }

    try {
      setSwitching(planId)
      const order = await createRazorpaySubscriptionOrder(planId)
      if (order?.sandboxMode) {
        const updated = await verifyRazorpaySubscriptionPayment({
          razorpayOrderId: order.orderId,
          razorpayPaymentId: 'pay_sandbox_' + Date.now(),
          razorpaySignature: 'sandbox_sig',
          planType: planId,
        })
        setSub(updated)
        setSuccess(`Sandbox payment verified! Upgraded to ${planId}.`)
        setSwitching('')
        return
      }

      const options = {
        key: order.keyId,
        amount: order.amount,
        currency: order.currency || 'INR',
        name: 'PayFlow Agent',
        description: `${planId} Plan — 30-Day Subscription`,
        order_id: order.orderId,
        prefill: {
          name: order.userName || '',
          email: order.userEmail || '',
        },
        theme: {
          color: '#2563eb',
        },
        handler: async function (response) {
          try {
            const updated = await verifyRazorpaySubscriptionPayment({
              razorpayOrderId: response.razorpay_order_id,
              razorpayPaymentId: response.razorpay_payment_id,
              razorpaySignature: response.razorpay_signature,
              planType: planId,
            })
            setSub(updated)
            setSuccess(`Payment verified! Your ${planId} plan is now active for 30 days.`)
          } catch (verifyErr) {
            setError(verifyErr?.message || 'Payment succeeded, but signature verification failed.')
          } finally {
            setSwitching('')
          }
        },
        modal: {
          ondismiss: function () {
            setSwitching('')
          },
        },
      }

      const rzp = new window.Razorpay(options)
      rzp.on('payment.failed', function (resp) {
        setError(resp?.error?.description || 'Razorpay payment failed. Please try again.')
        setSwitching('')
      })
      rzp.open()
    } catch (err) {
      setError(err?.message || 'Could not initiate Razorpay checkout')
      setSwitching('')
    }
  }

  if (loading) {
    return (
      <section className="card">
        <p>Loading subscription & usage...</p>
      </section>
    )
  }

  const currentPlan = sub?.planType || 'FREE'
  const invUsed = sub?.invoicesUsed ?? 0
  const invLimit = sub?.invoiceLimit ?? 5
  const aiUsed = sub?.aiCommandsUsed ?? 0
  const aiLimit = sub?.aiCommandLimit ?? 10

  const invPct = invLimit === -1 ? 15 : Math.min(100, Math.round((invUsed / invLimit) * 100))
  const aiPct = aiLimit === -1 ? 15 : Math.min(100, Math.round((aiUsed / aiLimit) * 100))

  return (
    <div style={{ display: 'grid', gap: '1.25rem' }}>
      <section className="card">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.75rem' }}>
          <div>
            <h2 style={{ margin: 0 }}>Subscription & Monthly Usage</h2>
            <p style={{ margin: '0.35rem 0 0', color: '#64748b' }}>
              Manage your PayFlow plan and track monthly invoice & AI Agent quotas.
            </p>
          </div>
          <span
            style={{
              padding: '0.4rem 0.9rem',
              borderRadius: '999px',
              fontWeight: 700,
              fontSize: '0.85rem',
              background: currentPlan === 'FREE' ? '#e2e8f0' : '#dbeafe',
              color: currentPlan === 'FREE' ? '#1e293b' : '#1d4ed8',
            }}
          >
            Current Plan: {currentPlan}
          </span>
        </div>

        {error && <p className="error-text" style={{ marginTop: '0.75rem' }}>{error}</p>}
        {success && (
          <p style={{ marginTop: '0.75rem', color: '#15803d', fontWeight: 600 }}>{success}</p>
        )}

        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))', gap: '1rem', marginTop: '1.25rem' }}>
          <div style={{ padding: '1rem', border: '1px solid #e2e8f0', borderRadius: '10px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', fontWeight: 600 }}>
              <span>Monthly Invoices</span>
              <span>{invLimit === -1 ? `${invUsed} / Unlimited` : `${invUsed} / ${invLimit}`}</span>
            </div>
            <div style={{ height: '8px', background: '#e2e8f0', borderRadius: '999px', marginTop: '0.6rem', overflow: 'hidden' }}>
              <div style={{ width: `${invPct}%`, height: '100%', background: invPct >= 100 ? '#dc2626' : '#2563eb' }} />
            </div>
          </div>

          <div style={{ padding: '1rem', border: '1px solid #e2e8f0', borderRadius: '10px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', fontWeight: 600 }}>
              <span>AI Agent Commands</span>
              <span>{aiLimit === -1 ? `${aiUsed} / Unlimited` : `${aiUsed} / ${aiLimit}`}</span>
            </div>
            <div style={{ height: '8px', background: '#e2e8f0', borderRadius: '999px', marginTop: '0.6rem', overflow: 'hidden' }}>
              <div style={{ width: `${aiPct}%`, height: '100%', background: aiPct >= 100 ? '#dc2626' : '#2563eb' }} />
            </div>
          </div>
        </div>
      </section>

      <section style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(270px, 1fr))', gap: '1rem' }}>
        {PLANS.map((plan) => {
          const isCurrent = currentPlan === plan.id
          return (
            <div
              key={plan.id}
              className="card"
              style={{
                display: 'flex',
                flexDirection: 'column',
                justifyContent: 'space-between',
                border: plan.popular ? '2px solid #2563eb' : '1px solid #e2e8f0',
              }}
            >
              <div>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <h3 style={{ margin: 0 }}>{plan.name}</h3>
                  {plan.popular && (
                    <span style={{ fontSize: '0.75rem', fontWeight: 700, background: '#dbeafe', color: '#1d4ed8', padding: '0.2rem 0.6rem', borderRadius: '999px' }}>
                      POPULAR
                    </span>
                  )}
                </div>
                <p style={{ fontSize: '1.5rem', fontWeight: 800, margin: '0.6rem 0 0.25rem' }}>{plan.price}</p>
                <p style={{ color: '#64748b', fontSize: '0.9rem', margin: '0 0 1rem' }}>{plan.subtitle}</p>
                <ul style={{ paddingLeft: '1.15rem', display: 'grid', gap: '0.5rem', color: '#334155', fontSize: '0.92rem' }}>
                  {plan.features.map((f) => (
                    <li key={f}>{f}</li>
                  ))}
                </ul>
              </div>

              <button
                type="button"
                className="btn-primary"
                disabled={isCurrent || switching === plan.id}
                onClick={() => handleSelectPlan(plan.id)}
                style={{
                  marginTop: '1.25rem',
                  width: '100%',
                  opacity: isCurrent ? 0.65 : 1,
                  cursor: isCurrent ? 'default' : 'pointer',
                }}
              >
                {isCurrent
                  ? 'Current Plan'
                  : switching === plan.id
                  ? 'Opening Checkout...'
                  : plan.id === 'FREE'
                  ? 'Downgrade to Starter'
                  : `Upgrade to ${plan.name}`}
              </button>
            </div>
          )
        })}
      </section>
    </div>
  )
}

export default Billing