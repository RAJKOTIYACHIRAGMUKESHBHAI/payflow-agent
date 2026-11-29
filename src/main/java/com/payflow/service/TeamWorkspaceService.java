package com.payflow.service;

import com.payflow.entity.MerchantSettings;
import com.payflow.entity.TeamInvitation;
import com.payflow.entity.UserAccount;
import com.payflow.repository.MerchantSettingsRepository;
import com.payflow.repository.TeamInvitationRepository;
import com.payflow.repository.UserAccountRepository;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class TeamWorkspaceService {

    private static final Logger log = LoggerFactory.getLogger(TeamWorkspaceService.class);
    public static final int MAX_AGENCY_SEATS = 5;

    private final CurrentUserService currentUserService;
    private final UserAccountRepository userAccountRepository;
    private final TeamInvitationRepository teamInvitationRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private MerchantSettingsRepository merchantSettingsRepository;

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String mailFrom;

    public TeamWorkspaceService(CurrentUserService currentUserService,
                                UserAccountRepository userAccountRepository,
                                TeamInvitationRepository teamInvitationRepository,
                                PasswordEncoder passwordEncoder,
                                AuditLogService auditLogService) {
        this.currentUserService = currentUserService;
        this.userAccountRepository = userAccountRepository;
        this.teamInvitationRepository = teamInvitationRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getTeamOverview() {
        Long selfId = currentUserService.requireAuthenticatedSelfId();
        Long workspaceOwnerId = currentUserService.requireCurrentUserId();

        UserAccount owner = userAccountRepository.findById(workspaceOwnerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Workspace owner not found"));

        boolean isAgency = isActiveAgencyPlan(owner);
        boolean isOwner = selfId.equals(workspaceOwnerId);

        var seats = new ArrayList<>();

        Map<String, Object> ownerSeat = new LinkedHashMap<>();
        ownerSeat.put("id", "owner-" + owner.getId());
        ownerSeat.put("memberId", owner.getId());
        ownerSeat.put("name", owner.getName());
        ownerSeat.put("email", owner.getEmail());
        ownerSeat.put("role", "OWNER");
        ownerSeat.put("status", "ACTIVE");
        ownerSeat.put("joinedAt", owner.getCreatedAt());
        seats.add(ownerSeat);

        List<UserAccount> members = userAccountRepository.findAllByWorkspaceOwnerId(workspaceOwnerId);
        for (UserAccount m : members) {
            Map<String, Object> seat = new LinkedHashMap<>();
            seat.put("id", "member-" + m.getId());
            seat.put("memberId", m.getId());
            seat.put("name", m.getName());
            seat.put("email", m.getEmail());
            seat.put("role", "MEMBER");
            seat.put("status", "ACTIVE");
            seat.put("joinedAt", m.getUpdatedAt());
            seats.add(seat);
        }

        int activeSeatCount = seats.size();

        List<TeamInvitation> pendingInvites = teamInvitationRepository
                .findAllByOwnerUserIdAndStatusOrderByCreatedAtDesc(workspaceOwnerId, "PENDING");
        for (TeamInvitation inv : pendingInvites) {
            Map<String, Object> pendingRow = new LinkedHashMap<>();
            pendingRow.put("id", "invite-" + inv.getId());
            pendingRow.put("inviteId", inv.getId());
            pendingRow.put("name", inv.getInviteeName());
            pendingRow.put("email", inv.getInviteeEmail());
            pendingRow.put("role", "MEMBER");
            pendingRow.put("status", "PENDING");
            pendingRow.put("invitedAt", inv.getCreatedAt());
            pendingRow.put("expiresAt", inv.getExpiresAt());
            seats.add(pendingRow);
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("isAgencyPlan", isAgency);
        response.put("isOwner", isOwner);
        response.put("workspaceOwnerName", resolveWorkspaceName(owner));
        response.put("workspaceOwnerEmail", owner.getEmail());
        response.put("usedSeats", activeSeatCount);
        response.put("pendingInvites", pendingInvites.size());
        response.put("maxSeats", MAX_AGENCY_SEATS);
        response.put("seats", seats);
        return response;
    }

    @Transactional
    public Map<String, Object> inviteMember(String rawEmail, String rawName, String baseUrl) {
        Long selfId = currentUserService.requireAuthenticatedSelfId();
        UserAccount owner = userAccountRepository.findById(selfId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        if (owner.getWorkspaceOwnerId() != null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the workspace owner can invite team members.");
        }
        if (!isActiveAgencyPlan(owner)) {
            throw new ResponseStatusException(
                    HttpStatus.PAYMENT_REQUIRED,
                    "Multi-user team seats (up to 5 seats) require an active Agency plan."
            );
        }
        if (rawEmail == null || rawEmail.isBlank() || !rawEmail.contains("@")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid member email address is required.");
        }

        String email = rawEmail.trim().toLowerCase();
        if (email.equalsIgnoreCase(owner.getEmail())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You are already the workspace owner.");
        }

        Optional<UserAccount> existingUserOpt = userAccountRepository.findByEmail(email);
        if (existingUserOpt.isPresent()) {
            UserAccount existing = existingUserOpt.get();
            if (owner.getId().equals(existing.getWorkspaceOwnerId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This user is already an active member of your team.");
            }
            if (existing.getWorkspaceOwnerId() != null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This user already belongs to another Agency workspace.");
            }
            if (userAccountRepository.countByWorkspaceOwnerId(existing.getId()) > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This user owns an Agency team and cannot be added as a member.");
            }
        }

        String displayName = (rawName != null && !rawName.isBlank())
                ? rawName.trim()
                : email.substring(0, email.indexOf('@'));

        Optional<TeamInvitation> existingInviteOpt = teamInvitationRepository
                .findFirstByOwnerUserIdAndInviteeEmailIgnoreCaseAndStatus(owner.getId(), email, "PENDING");

        long activeMembers = userAccountRepository.countByWorkspaceOwnerId(owner.getId());
        long pendingCount = teamInvitationRepository.countByOwnerUserIdAndStatus(owner.getId(), "PENDING");
        long reservedTotal = 1 + activeMembers + (existingInviteOpt.isPresent() ? pendingCount - 1 : pendingCount);

        if (reservedTotal >= MAX_AGENCY_SEATS) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Agency seat limit reached (" + MAX_AGENCY_SEATS + " / " + MAX_AGENCY_SEATS + " seats active or pending)."
            );
        }

        TeamInvitation invitation = existingInviteOpt.orElseGet(TeamInvitation::new);
        invitation.setOwnerUserId(owner.getId());
        invitation.setInviteeName(displayName);
        invitation.setInviteeEmail(email);
        invitation.setToken(UUID.randomUUID().toString());
        invitation.setStatus("PENDING");
        if (invitation.getCreatedAt() == null) {
            invitation.setCreatedAt(Instant.now());
        }
        invitation.setExpiresAt(Instant.now().plus(48, ChronoUnit.HOURS));
        invitation.setRespondedAt(null);
        teamInvitationRepository.save(invitation);

        String approvalUrl = buildApprovalUrl(baseUrl, invitation.getToken());
        boolean emailDispatched = sendApprovalInviteEmail(owner, invitation, approvalUrl);

        auditLogService.logAction(
                "MERCHANT",
                "SEND_TEAM_INVITE",
                "TEAM_INVITE",
                invitation.getId(),
                "Sent approval invitation email to " + email + " (dispatched=" + emailDispatched + ")",
                "SUCCESS"
        );

        Map<String, Object> result = getTeamOverview();
        result.put("invitedEmail", email);
        result.put("emailDispatched", emailDispatched);
        result.put("approvalUrl", approvalUrl);
        return result;
    }

    @Transactional
    public Map<String, Object> resendInvitation(Long inviteId, String baseUrl) {
        Long selfId = currentUserService.requireAuthenticatedSelfId();
        UserAccount owner = userAccountRepository.findById(selfId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        TeamInvitation invitation = teamInvitationRepository.findById(inviteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invitation not found."));

        if (!owner.getId().equals(invitation.getOwnerUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to manage this invitation.");
        }
        if (!"PENDING".equals(invitation.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only pending invitations can be resent.");
        }

        invitation.setExpiresAt(Instant.now().plus(48, ChronoUnit.HOURS));
        teamInvitationRepository.save(invitation);

        String approvalUrl = buildApprovalUrl(baseUrl, invitation.getToken());
        boolean emailDispatched = sendApprovalInviteEmail(owner, invitation, approvalUrl);

        Map<String, Object> result = getTeamOverview();
        result.put("invitedEmail", invitation.getInviteeEmail());
        result.put("emailDispatched", emailDispatched);
        result.put("approvalUrl", approvalUrl);
        return result;
    }

    @Transactional
    public Map<String, Object> cancelInvitation(Long inviteId) {
        Long selfId = currentUserService.requireAuthenticatedSelfId();
        TeamInvitation invitation = teamInvitationRepository.findById(inviteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invitation not found."));

        if (!selfId.equals(invitation.getOwnerUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to cancel this invitation.");
        }
        if (!"PENDING".equals(invitation.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invitation is no longer pending.");
        }

        invitation.setStatus("CANCELLED");
        invitation.setRespondedAt(Instant.now());
        teamInvitationRepository.save(invitation);

        auditLogService.logAction(
                "MERCHANT",
                "CANCEL_TEAM_INVITE",
                "TEAM_INVITE",
                invitation.getId(),
                "Cancelled pending invitation for " + invitation.getInviteeEmail(),
                "SUCCESS"
        );

        return getTeamOverview();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getInvitationForReview(String token) {
        if (token == null || token.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing invitation token.");
        }
        TeamInvitation inv = teamInvitationRepository.findByToken(token.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invalid invitation link."));

        UserAccount owner = userAccountRepository.findById(inv.getOwnerUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace owner no longer exists."));

        boolean expired = Instant.now().isAfter(inv.getExpiresAt());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", inv.getToken());
        data.put("inviteeName", inv.getInviteeName());
        data.put("inviteeEmail", inv.getInviteeEmail());
        data.put("workspaceName", resolveWorkspaceName(owner));
        data.put("ownerName", owner.getName());
        data.put("ownerEmail", owner.getEmail());
        data.put("status", expired && "PENDING".equals(inv.getStatus()) ? "EXPIRED" : inv.getStatus());
        return data;
    }

    @Transactional
    public Map<String, Object> respondToInvitation(String token, boolean approve) {
        if (token == null || token.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing invitation token.");
        }
        TeamInvitation inv = teamInvitationRepository.findByToken(token.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invalid invitation link."));

        UserAccount owner = userAccountRepository.findById(inv.getOwnerUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace owner not found."));

        String workspaceName = resolveWorkspaceName(owner);

        if ("ACTIVE".equals(inv.getStatus())) {
            Map<String, Object> already = new LinkedHashMap<>();
            already.put("status", "ACTIVE");
            already.put("workspaceName", workspaceName);
            already.put("inviteeEmail", inv.getInviteeEmail());
            already.put("message", "You have already approved this invitation and joined " + workspaceName + ".");
            return already;
        }

        if (!"PENDING".equals(inv.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This invitation is " + inv.getStatus().toLowerCase() + " and cannot be used.");
        }

        if (Instant.now().isAfter(inv.getExpiresAt())) {
            inv.setStatus("EXPIRED");
            inv.setRespondedAt(Instant.now());
            teamInvitationRepository.save(inv);
            throw new ResponseStatusException(HttpStatus.GONE, "This invitation link has expired. Ask the workspace owner to resend it.");
        }

        if (!approve) {
            inv.setStatus("DECLINED");
            inv.setRespondedAt(Instant.now());
            teamInvitationRepository.save(inv);

            auditLogService.logAction(
                    "INVITEE",
                    "DECLINE_TEAM_INVITE",
                    "TEAM_INVITE",
                    inv.getId(),
                    inv.getInviteeEmail() + " declined workspace invitation",
                    "SUCCESS"
            );

            Map<String, Object> declined = new LinkedHashMap<>();
            declined.put("status", "DECLINED");
            declined.put("workspaceName", workspaceName);
            declined.put("inviteeEmail", inv.getInviteeEmail());
            declined.put("message", "You declined the invitation to join " + workspaceName + ".");
            return declined;
        }

        if (!isActiveAgencyPlan(owner)) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "The workspace owner's Agency plan is no longer active.");
        }
        long currentMembers = userAccountRepository.countByWorkspaceOwnerId(owner.getId());
        if (1 + currentMembers >= MAX_AGENCY_SEATS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "All 5 seats in this workspace are already occupied.");
        }

        String email = inv.getInviteeEmail().trim().toLowerCase();
        Optional<UserAccount> existingOpt = userAccountRepository.findByEmail(email);
        String tempPassword = null;
        UserAccount member;

        if (existingOpt.isPresent()) {
            member = existingOpt.get();
            if (member.getWorkspaceOwnerId() != null && !owner.getId().equals(member.getWorkspaceOwnerId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Your account already belongs to another Agency workspace.");
            }
            if (userAccountRepository.countByWorkspaceOwnerId(member.getId()) > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Your account owns an Agency team and cannot join as a member.");
            }
            member.setWorkspaceOwnerId(owner.getId());
            member.setWorkspaceRole("MEMBER");
            member.setUpdatedAt(Instant.now());
            userAccountRepository.save(member);
        } else {
            tempPassword = generateTempPassword();
            member = new UserAccount();
            member.setName(inv.getInviteeName());
            member.setEmail(email);
            member.setPasswordHash(passwordEncoder.encode(tempPassword));
            member.setAuthProvider("LOCAL");
            member.setEmailVerified(true);
            member.setPlanType("FREE");
            member.setWorkspaceOwnerId(owner.getId());
            member.setWorkspaceRole("MEMBER");
            member.setCreatedAt(Instant.now());
            member.setUpdatedAt(Instant.now());
            userAccountRepository.save(member);
        }

        inv.setStatus("ACTIVE");
        inv.setRespondedAt(Instant.now());
        teamInvitationRepository.save(inv);

        sendWelcomeEmailBestEffort(owner, member, workspaceName, tempPassword);

        auditLogService.logAction(
                "INVITEE",
                "APPROVE_TEAM_INVITE",
                "USER",
                member.getId(),
                member.getEmail() + " approved invitation and joined Agency workspace",
                "SUCCESS"
        );

        Map<String, Object> approved = new LinkedHashMap<>();
        approved.put("status", "ACTIVE");
        approved.put("workspaceName", workspaceName);
        approved.put("inviteeEmail", member.getEmail());
        approved.put("newAccountCreated", tempPassword != null);
        if (tempPassword != null) {
            approved.put("temporaryPassword", tempPassword);
        }
        approved.put("message", "Invitation approved! You are now an active member of " + workspaceName + ".");
        return approved;
    }

    @Transactional
    public Map<String, Object> removeMember(Long memberId) {
        Long selfId = currentUserService.requireAuthenticatedSelfId();
        UserAccount owner = userAccountRepository.findById(selfId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        if (memberId == null || memberId.equals(owner.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot remove the workspace owner.");
        }

        UserAccount member = userAccountRepository.findById(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team member not found."));

        if (!owner.getId().equals(member.getWorkspaceOwnerId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This user is not in your Agency workspace.");
        }

        member.setWorkspaceOwnerId(null);
        member.setWorkspaceRole("OWNER");
        member.setUpdatedAt(Instant.now());
        userAccountRepository.save(member);

        auditLogService.logAction(
                "MERCHANT",
                "REMOVE_TEAM_MEMBER",
                "USER",
                member.getId(),
                "Removed " + member.getEmail() + " from Agency workspace",
                "SUCCESS"
        );

        return getTeamOverview();
    }

    @Transactional
    public Map<String, Object> leaveWorkspace() {
        Long selfId = currentUserService.requireAuthenticatedSelfId();
        UserAccount self = userAccountRepository.findById(selfId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        if (self.getWorkspaceOwnerId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You are not currently a member of a shared workspace.");
        }

        self.setWorkspaceOwnerId(null);
        self.setWorkspaceRole("OWNER");
        self.setUpdatedAt(Instant.now());
        userAccountRepository.save(self);

        return getTeamOverview();
    }

    private String resolveWorkspaceName(UserAccount owner) {
        if (merchantSettingsRepository != null) {
            Optional<MerchantSettings> settingsOpt = merchantSettingsRepository.findByUserId(owner.getId());
            if (settingsOpt.isPresent() && settingsOpt.get().getBusinessName() != null && !settingsOpt.get().getBusinessName().isBlank()) {
                return settingsOpt.get().getBusinessName().trim();
            }
        }
        return owner.getName() != null ? owner.getName() : "PayFlow Agency";
    }

    private String buildApprovalUrl(String baseUrl, String token) {
        String cleanBase = (baseUrl != null && !baseUrl.isBlank())
                ? baseUrl.replaceAll("/+$", "")
                : "http://localhost:8080";
        return cleanBase + "/api/team/invitations/review?token=" + token;
    }

    private boolean isActiveAgencyPlan(UserAccount user) {
        if (user == null || user.getPlanType() == null) return false;
        if (!"AGENCY".equalsIgnoreCase(user.getPlanType().trim())) return false;
        return user.getPlanExpiresAt() == null || user.getPlanExpiresAt().isAfter(Instant.now());
    }

    private String generateTempPassword() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#";
        SecureRandom rng = new SecureRandom();
        StringBuilder sb = new StringBuilder(12);
        for (int i = 0; i < 12; i++) {
            sb.append(chars.charAt(rng.nextInt(chars.length())));
        }
        return sb.toString();
    }

    private boolean sendApprovalInviteEmail(UserAccount owner, TeamInvitation inv, String approvalUrl) {
        String workspaceName = resolveWorkspaceName(owner);
        if (mailSender == null || mailFrom == null || mailFrom.isBlank()) {
            log.warn("SMTP not configured (set MAIL_USERNAME & MAIL_PASSWORD). Approval URL for {}: {}", inv.getInviteeEmail(), approvalUrl);
            return false;
        }
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(inv.getInviteeEmail());
            helper.setSubject("Action Required: Approve invitation to join " + workspaceName + " on PayFlow");

            String html = "<div style='font-family:Arial,sans-serif;max-width:560px;margin:0 auto;padding:24px;border:1px solid #e2e8f0;border-radius:10px;'>"
                    + "<h2 style='color:#0f172a;margin-top:0;'>Workspace Invitation</h2>"
                    + "<p style='color:#334155;font-size:15px;'>Hello <strong>" + esc(inv.getInviteeName()) + "</strong>,</p>"
                    + "<p style='color:#334155;font-size:15px;'><strong>" + esc(owner.getName()) + "</strong> (" + esc(owner.getEmail()) + ") has invited you to join <strong>" + esc(workspaceName) + "</strong> on PayFlow Agent.</p>"
                    + "<p style='color:#475569;font-size:14px;'>You will only be added to the team once you review and approve this invitation:</p>"
                    + "<div style='margin:24px 0;'>"
                    + "<a href='" + approvalUrl + "' style='background:#2563eb;color:#ffffff;padding:12px 22px;text-decoration:none;border-radius:6px;font-weight:bold;display:inline-block;'>Review &amp; Approve Invitation</a>"
                    + "</div>"
                    + "<p style='color:#64748b;font-size:12px;'>Or open this link in your browser:<br/><a href='" + approvalUrl + "'>" + approvalUrl + "</a></p>"
                    + "<p style='color:#94a3b8;font-size:12px;margin-bottom:0;'>This invitation expires in 48 hours.</p>"
                    + "</div>";

            helper.setText(html, true);
            mailSender.send(mimeMessage);
            return true;
        } catch (Exception e) {
            log.error("Failed to send invite email to {}: {}", inv.getInviteeEmail(), e.getMessage());
            return false;
        }
    }

    private void sendWelcomeEmailBestEffort(UserAccount owner, UserAccount member, String workspaceName, String tempPassword) {
        if (mailSender == null || mailFrom == null || mailFrom.isBlank()) return;
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(member.getEmail());
            helper.setSubject("Welcome to " + workspaceName + " on PayFlow Agent");

            String credsHtml = (tempPassword != null)
                    ? "<p style='background:#f8fafc;padding:12px;border-radius:6px;border:1px solid #cbd5e1;'>"
                      + "<strong>Login Email:</strong> " + esc(member.getEmail()) + "<br/>"
                      + "<strong>Temporary Password:</strong> <code>" + esc(tempPassword) + "</code></p>"
                    : "<p>Sign in with your existing PayFlow Agent account (<strong>" + esc(member.getEmail()) + "</strong>) to access the workspace.</p>";

            String html = "<div style='font-family:Arial,sans-serif;max-width:560px;margin:0 auto;padding:24px;border:1px solid #e2e8f0;border-radius:10px;'>"
                    + "<h2 style='color:#16a34a;margin-top:0;'>You're In!</h2>"
                    + "<p>Hello <strong>" + esc(member.getName()) + "</strong>, your membership in <strong>" + esc(workspaceName) + "</strong> is now active.</p>"
                    + credsHtml
                    + "</div>";

            helper.setText(html, true);
            mailSender.send(mimeMessage);
        } catch (Exception ignored) {
        }
    }

    private String esc(String val) {
        if (val == null) return "";
        return val.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}