import { useEffect, useState } from 'react'
import {
  cancelTeamInvite,
  getAuditLogs,
  getMerchantSettings,
  getTeamWorkspace,
  inviteTeamMember,
  leaveTeamWorkspace,
  removeTeamMember,
  resendTeamInvite,
  updateMerchantSettings,
} from '../api.js'

const initialForm = {
  businessName: '',
  email: '',
  defaultCurrency: '',
  timezone: '',
  maxReminders: '',
  cooldownDays: '',
  gstin: '',
  businessAddress: '',
  paymentNotes: '',
}

function Settings() {
  const [form, setForm] = useState(initialForm)
  const [loadingSettings, setLoadingSettings] = useState(false)
  const [savingSettings, setSavingSettings] = useState(false)
  const [settingsError, setSettingsError] = useState('')
  const [settingsNotice, setSettingsNotice] = useState('')

  const [team, setTeam] = useState(null)
  const [loadingTeam, setLoadingTeam] = useState(false)
  const [inviting, setInviting] = useState(false)
  const [busyRowId, setBusyRowId] = useState('')
  const [inviteName, setInviteName] = useState('')
  const [inviteEmail, setInviteEmail] = useState('')
  const [teamError, setTeamError] = useState('')
  const [teamNotice, setTeamNotice] = useState('')
  const [fallbackApprovalUrl, setFallbackApprovalUrl] = useState('')
  const [lastSyncedAt, setLastSyncedAt] = useState('')

  const [auditLogs, setAuditLogs] = useState([])
  const [loadingAudit, setLoadingAudit] = useState(false)
  const [auditError, setAuditError] = useState('')

  const loadSettings = () => {
    setLoadingSettings(true)
    setSettingsError('')
    return getMerchantSettings()
      .then((data) => {
        setForm({
          businessName: data?.businessName || '',
          email: data?.email || '',
          defaultCurrency: data?.defaultCurrency || '',
          timezone: data?.timezone || '',
          maxReminders: data?.maxReminders ?? '',
          cooldownDays: data?.cooldownDays ?? '',
          gstin: data?.gstin || '',
          businessAddress: data?.businessAddress || '',
          paymentNotes: data?.paymentNotes || '',
        })
      })
      .catch((err) => {
        setSettingsError(err?.message || 'Failed to load merchant settings.')
      })
      .finally(() => setLoadingSettings(false))
  }

  const loadTeam = (silent = false) => {
    if (!silent) {
      setLoadingTeam(true)
      setTeamError('')
    }
    return getTeamWorkspace()
      .then((data) => {
        setTeam(data)
        setLastSyncedAt(new Date().toLocaleTimeString())
      })
      .catch((err) => {
        if (!silent) setTeamError(err?.message || 'Failed to load team workspace.')
      })
      .finally(() => {
        if (!silent) setLoadingTeam(false)
      })
  }

  const loadAuditLogs = () => {
    setLoadingAudit(true)
    setAuditError('')
    return getAuditLogs()
      .then((data) => {
        setAuditLogs(Array.isArray(data) ? data : [])
      })
      .catch((err) => {
        setAuditError(err?.message || 'Failed to load audit logs.')
      })
      .finally(() => setLoadingAudit(false))
  }

  useEffect(() => {
    loadSettings()
    loadTeam(false)
    loadAuditLogs()

    const livePoll = setInterval(() => {
      loadTeam(true)
    }, 4000)

    return () => clearInterval(livePoll)
  }, [])

  const onSave = async (event) => {
    event.preventDefault()
    setSavingSettings(true)
    setSettingsError('')
    setSettingsNotice('')

    try {
      const payload = {
        businessName: form.businessName.trim(),
        email: form.email.trim(),
        defaultCurrency: form.defaultCurrency.trim().toUpperCase(),
        timezone: form.timezone.trim(),
        maxReminders: Number(form.maxReminders),
        cooldownDays: Number(form.cooldownDays),
        gstin: form.gstin.trim(),
        businessAddress: form.businessAddress.trim(),
        paymentNotes: form.paymentNotes.trim(),
      }
      const updated = await updateMerchantSettings(payload)
      setForm({
        businessName: updated?.businessName || '',
        email: updated?.email || '',
        defaultCurrency: updated?.defaultCurrency || '',
        timezone: updated?.timezone || '',
        maxReminders: updated?.maxReminders ?? '',
        cooldownDays: updated?.cooldownDays ?? '',
        gstin: updated?.gstin || '',
        businessAddress: updated?.businessAddress || '',
        paymentNotes: updated?.paymentNotes || '',
      })
      setSettingsNotice('Settings updated successfully.')
    } catch (err) {
      setSettingsError(err?.message || 'Failed to update settings.')
    } finally {
      setSavingSettings(false)
    }
  }

  const onInviteMember = async (event) => {
    event.preventDefault()
    if (!inviteEmail.trim()) return
    setInviting(true)
    setTeamError('')
    setTeamNotice('')
    setFallbackApprovalUrl('')
    try {
      const updated = await inviteTeamMember({
        name: inviteName.trim(),
        email: inviteEmail.trim(),
      })
      setTeam(updated)
      setInviteName('')
      setInviteEmail('')
      if (updated?.emailDispatched) {
        setTeamNotice(
          `Approval email sent to ${updated.invitedEmail}. Member will become Active once they approve from their email.`
        )
      } else {
        setTeamNotice(
          `Invitation created for ${updated.invitedEmail} (Status: Pending Approval). Configure MAIL_USERNAME & MAIL_PASSWORD to auto-send Gmail, or share the approval link below:`
        )
        setFallbackApprovalUrl(updated?.approvalUrl || '')
      }
      loadAuditLogs()
    } catch (err) {
      setTeamError(err?.message || 'Failed to send invitation.')
    } finally {
      setInviting(false)
    }
  }

  const onResendInvite = async (inviteId, email) => {
    setBusyRowId(`invite-${inviteId}`)
    setTeamError('')
    setTeamNotice('')
    setFallbackApprovalUrl('')
    try {
      const updated = await resendTeamInvite(inviteId)
      setTeam(updated)
      if (updated?.emailDispatched) {
        setTeamNotice(`Approval email resent to ${email}.`)
      } else {
        setTeamNotice(`SMTP not configured yet. Approval link for ${email}:`)
        setFallbackApprovalUrl(updated?.approvalUrl || '')
      }
    } catch (err) {
      setTeamError(err?.message || 'Could not resend invitation.')
    } finally {
      setBusyRowId('')
    }
  }

  const onCancelInvite = async (inviteId, email) => {
    setBusyRowId(`invite-${inviteId}`)
    setTeamError('')
    setTeamNotice('')
    setFallbackApprovalUrl('')
    try {
      const updated = await cancelTeamInvite(inviteId)
      setTeam(updated)
      setTeamNotice(`Cancelled pending invitation for ${email}.`)
      loadAuditLogs()
    } catch (err) {
      setTeamError(err?.message || 'Could not cancel invitation.')
    } finally {
      setBusyRowId('')
    }
  }

  const onRemoveMember = async (memberId, email) => {
    setBusyRowId(`member-${memberId}`)
    setTeamError('')
    setTeamNotice('')
    try {
      const updated = await removeTeamMember(memberId)
      setTeam(updated)
      setTeamNotice(`Removed ${email} from workspace.`)
      loadAuditLogs()
    } catch (err) {
      setTeamError(err?.message || 'Could not remove team member.')
    } finally {
      setBusyRowId('')
    }
  }

  const onLeaveWorkspace = async () => {
    setTeamError('')
    setTeamNotice('')
    try {
      const updated = await leaveTeamWorkspace()
      setTeam(updated)
      setTeamNotice('You left the shared Agency workspace and returned to your own account.')
    } catch (err) {
      setTeamError(err?.message || 'Could not leave workspace.')
    }
  }

  const totalReserved = (team?.usedSeats ?? 1) + (team?.pendingInvites ?? 0)

  return (
    <section className="page">
      <div className="page-header">
        <div>
          <h2>Settings, Team & Audit</h2>
          <p className="muted">Merchant profile, Pro PDF branding, Agency team seats, and audit trail.</p>
        </div>
      </div>

      <article className="panel">
        <div className="panel-head">
          <h3>Merchant Settings</h3>
          <button type="button" className="btn secondary" onClick={loadSettings} disabled={loadingSettings}>
            {loadingSettings ? 'Refreshing...' : 'Refresh'}
          </button>
        </div>

        {settingsNotice && <p className="state-info">{settingsNotice}</p>}
        {settingsError && <p className="state-error">{settingsError}</p>}

        <form className="form-grid" onSubmit={onSave}>
          <label className="field">
            Business Name
            <input
              type="text"
              required
              value={form.businessName}
              onChange={(e) => setForm((prev) => ({ ...prev, businessName: e.target.value }))}
            />
          </label>

          <label className="field">
            Merchant Email
            <input
              type="email"
              required
              value={form.email}
              onChange={(e) => setForm((prev) => ({ ...prev, email: e.target.value }))}
            />
          </label>

          <label className="field">
            Default Currency
            <input
              type="text"
              required
              value={form.defaultCurrency}
              onChange={(e) => setForm((prev) => ({ ...prev, defaultCurrency: e.target.value.toUpperCase() }))}
            />
          </label>

          <label className="field">
            Timezone
            <input
              type="text"
              required
              value={form.timezone}
              onChange={(e) => setForm((prev) => ({ ...prev, timezone: e.target.value }))}
            />
          </label>

          <label className="field">
            Max Reminders
            <input
              type="number"
              min="0"
              required
              value={form.maxReminders}
              onChange={(e) => setForm((prev) => ({ ...prev, maxReminders: e.target.value }))}
            />
          </label>

          <label className="field">
            Cooldown Days
            <input
              type="number"
              min="0"
              required
              value={form.cooldownDays}
              onChange={(e) => setForm((prev) => ({ ...prev, cooldownDays: e.target.value }))}
            />
          </label>

          <label className="field">
            GSTIN / Tax ID (Pro PDF Branding)
            <input
              type="text"
              placeholder="e.g. 24AAACP1234F1Z5"
              value={form.gstin}
              onChange={(e) => setForm((prev) => ({ ...prev, gstin: e.target.value }))}
            />
          </label>

          <label className="field">
            Business Address (Pro PDF Branding)
            <input
              type="text"
              placeholder="City, State, Country"
              value={form.businessAddress}
              onChange={(e) => setForm((prev) => ({ ...prev, businessAddress: e.target.value }))}
            />
          </label>

          <label className="field form-grid-full">
            Payment / UPI Instructions (Pro PDF Footer)
            <input
              type="text"
              placeholder="e.g. UPI: studio@okicici | NEFT: HDFC0001234"
              value={form.paymentNotes}
              onChange={(e) => setForm((prev) => ({ ...prev, paymentNotes: e.target.value }))}
            />
          </label>

          <div className="form-actions form-grid-full">
            <button type="submit" className="btn primary" disabled={savingSettings}>
              {savingSettings ? 'Saving...' : 'Save Settings'}
            </button>
          </div>
        </form>
      </article>

      <article className="panel">
        <div className="panel-head">
          <div>
            <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
              <h3 style={{ margin: 0 }}>
                Agency Team Workspace ({team?.usedSeats ?? 1} / {team?.maxSeats ?? 5} Active Seats
                {(team?.pendingInvites ?? 0) > 0 ? ` • ${team.pendingInvites} Pending` : ''})
              </h3>
              <span
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: '6px',
                  fontSize: '12px',
                  fontWeight: 600,
                  padding: '2px 10px',
                  borderRadius: '999px',
                  background: '#ecfdf5',
                  color: '#047857',
                  border: '1px solid #a7f3d0',
                }}
              >
                <span style={{ width: '7px', height: '7px', borderRadius: '50%', background: '#10b981' }} />
                Live Status{lastSyncedAt ? ` (${lastSyncedAt})` : ''}
              </span>
            </div>
            <p className="muted" style={{ margin: '0.25rem 0 0' }}>
              Invite teammates via email. Members are added only after approving the invitation link sent to their inbox.
            </p>
          </div>
          <div style={{ display: 'flex', gap: '8px' }}>
            <button type="button" className="btn secondary" onClick={() => loadTeam(false)} disabled={loadingTeam}>
              {loadingTeam ? 'Syncing...' : 'Sync Now'}
            </button>
            {team && !team.isOwner && (
              <button type="button" className="btn secondary" onClick={onLeaveWorkspace}>
                Leave Workspace
              </button>
            )}
          </div>
        </div>

        {teamNotice && <p className="state-info">{teamNotice}</p>}
        {fallbackApprovalUrl && (
          <p className="state-info" style={{ wordBreak: 'break-all' }}>
            Approval Link:{' '}
            <a href={fallbackApprovalUrl} target="_blank" rel="noreferrer">
              {fallbackApprovalUrl}
            </a>
          </p>
        )}
        {teamError && <p className="state-error">{teamError}</p>}

        {team?.isOwner && (
          <form className="form-grid" onSubmit={onInviteMember} style={{ marginBottom: '1rem' }}>
            <label className="field">
              Member Name
              <input
                type="text"
                placeholder="e.g. Riya Patel"
                value={inviteName}
                onChange={(e) => setInviteName(e.target.value)}
              />
            </label>

            <label className="field">
              Member Email
              <input
                type="email"
                required
                placeholder="teammate@agency.com"
                value={inviteEmail}
                onChange={(e) => setInviteEmail(e.target.value)}
              />
            </label>

            <div className="form-actions form-grid-full">
              <button
                type="submit"
                className="btn primary"
                disabled={inviting || !team?.isAgencyPlan || totalReserved >= (team?.maxSeats ?? 5)}
              >
                {inviting
                  ? 'Sending Invite Email...'
                  : !team?.isAgencyPlan
                  ? 'Upgrade to Agency to Invite Team'
                  : 'Send Email Invitation'}
              </button>
            </div>
          </form>
        )}

        {Array.isArray(team?.seats) && team.seats.length > 0 && (
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>Name</th>
                  <th>Email</th>
                  <th>Role</th>
                  <th>Live Status</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {team.seats.map((seat) => {
                  const isPending = seat.status === 'PENDING'
                  return (
                    <tr key={seat.id}>
                      <td>{seat.name}</td>
                      <td>{seat.email}</td>
                      <td>{seat.role}</td>
                      <td>
                        {isPending ? (
                          <span
                            style={{
                              display: 'inline-block',
                              padding: '3px 10px',
                              borderRadius: '999px',
                              fontSize: '12px',
                              fontWeight: 600,
                              background: '#fef3c7',
                              color: '#b45309',
                              border: '1px solid #fcd34d',
                            }}
                          >
                            Pending Approval
                          </span>
                        ) : (
                          <span
                            style={{
                              display: 'inline-block',
                              padding: '3px 10px',
                              borderRadius: '999px',
                              fontSize: '12px',
                              fontWeight: 600,
                              background: '#dcfce7',
                              color: '#15803d',
                              border: '1px solid #86efac',
                            }}
                          >
                            Active
                          </span>
                        )}
                      </td>
                      <td>
                        {team.isOwner && isPending ? (
                          <div style={{ display: 'flex', gap: '6px' }}>
                            <button
                              type="button"
                              className="btn secondary"
                              disabled={busyRowId === seat.id}
                              onClick={() => onResendInvite(seat.inviteId, seat.email)}
                            >
                              Resend Mail
                            </button>
                            <button
                              type="button"
                              className="btn secondary"
                              disabled={busyRowId === seat.id}
                              onClick={() => onCancelInvite(seat.inviteId, seat.email)}
                            >
                              Cancel
                            </button>
                          </div>
                        ) : team.isOwner && seat.role === 'MEMBER' ? (
                          <button
                            type="button"
                            className="btn secondary"
                            disabled={busyRowId === seat.id}
                            onClick={() => onRemoveMember(seat.memberId, seat.email)}
                          >
                            Remove
                          </button>
                        ) : (
                          '-'
                        )}
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
      </article>

      <article className="panel">
        <div className="panel-head">
          <h3>Audit Logs (Read-only)</h3>
          <button type="button" className="btn secondary" onClick={loadAuditLogs} disabled={loadingAudit}>
            {loadingAudit ? 'Refreshing...' : 'Refresh'}
          </button>
        </div>

        {auditError && <p className="state-error">{auditError}</p>}
        {loadingAudit && <p className="state-info">Loading audit logs...</p>}
        {!loadingAudit && !auditError && auditLogs.length === 0 && (
          <p className="state-info">No audit logs returned by backend.</p>
        )}

        {!loadingAudit && auditLogs.length > 0 && (
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>Timestamp</th>
                  <th>Actor</th>
                  <th>Action</th>
                  <th>Target</th>
                  <th>Outcome</th>
                  <th>Details</th>
                </tr>
              </thead>
              <tbody>
                {auditLogs.map((log) => (
                  <tr key={log.id}>
                    <td>{log.timestamp || '-'}</td>
                    <td>{log.actor || '-'}</td>
                    <td>{log.action || '-'}</td>
                    <td>
                      {log.targetType || '-'}
                      {log.targetId !== null && log.targetId !== undefined ? ` #${log.targetId}` : ''}
                    </td>
                    <td>{log.outcome || '-'}</td>
                    <td>{log.details || '-'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </article>
    </section>
  )
}

export default Settings