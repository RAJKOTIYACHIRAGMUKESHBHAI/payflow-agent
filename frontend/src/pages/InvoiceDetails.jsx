import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { downloadInvoicePdf, getInvoiceById } from '../api.js'

function InvoiceDetails() {
  const { id } = useParams()
  const [invoice, setInvoice] = useState(null)
  const [loading, setLoading] = useState(false)
  const [downloading, setDownloading] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    if (!id) return
    setLoading(true)
    setError('')
    getInvoiceById(id)
      .then((data) => setInvoice(data))
      .catch((err) => {
        setInvoice(null)
        setError(err?.message || 'Failed to load invoice details.')
      })
      .finally(() => setLoading(false))
  }, [id])

  const handleDownloadPdf = async () => {
    if (!invoice) return
    try {
      setDownloading(true)
      await downloadInvoicePdf(invoice.id, invoice.invoiceNumber)
    } catch (err) {
      setError(err?.message || 'Could not download invoice PDF.')
    } finally {
      setDownloading(false)
    }
  }

  return (
    <section className="page">
      <div className="page-header">
        <div>
          <h2>Invoice Details</h2>
          <p className="muted">View details and export branded PDF invoice.</p>
        </div>
        <div style={{ display: 'flex', gap: '0.6rem', alignItems: 'center' }}>
          {invoice && (
            <button
              type="button"
              className="btn primary"
              onClick={handleDownloadPdf}
              disabled={downloading}
            >
              {downloading ? 'Generating PDF...' : 'Download PDF'}
            </button>
          )}
          <Link className="link-btn" to="/invoices">
            Back to invoices
          </Link>
        </div>
      </div>

      {loading && <p className="state-info">Loading invoice details...</p>}
      {!loading && error && <p className="state-error">{error}</p>}

      {!loading && !error && invoice && (
        <article className="panel">
          <div className="details-grid">
            <div><strong>ID:</strong> {invoice.id}</div>
            <div><strong>Invoice #:</strong> {invoice.invoiceNumber}</div>
            <div><strong>Client:</strong> {invoice.clientName || '-'}</div>
            <div><strong>Client Email:</strong> {invoice.clientEmail || '-'}</div>
            <div>
              <strong>Amount:</strong> {invoice.currency} {invoice.amount}
            </div>
            <div><strong>Status:</strong> {invoice.status || '-'}</div>
            <div><strong>Issue Date:</strong> {invoice.issueDate || '-'}</div>
            <div><strong>Due Date:</strong> {invoice.dueDate || '-'}</div>
            <div className="details-row-full">
              <strong>Description:</strong> {invoice.description || '-'}
            </div>
            <div className="details-row-full">
              <strong>PayPal Order ID:</strong> {invoice.paypalOrderId || '-'}
            </div>
            <div className="details-row-full">
              <strong>PayPal Payment URL:</strong>{' '}
              {invoice.paypalPaymentLink ? (
                <a href={invoice.paypalPaymentLink} target="_blank" rel="noreferrer">
                  {invoice.paypalPaymentLink}
                </a>
              ) : (
                'Not available from backend for this invoice.'
              )}
            </div>
          </div>
        </article>
      )}
    </section>
  )
}

export default InvoiceDetails