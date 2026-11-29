package com.payflow.controller;

import com.payflow.service.TeamWorkspaceService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.Map;

@RestController
@RequestMapping("/api/team")
public class TeamWorkspaceController {

    private final TeamWorkspaceService teamWorkspaceService;

    public TeamWorkspaceController(TeamWorkspaceService teamWorkspaceService) {
        this.teamWorkspaceService = teamWorkspaceService;
    }

    @GetMapping
    public Map<String, Object> getTeam() {
        return teamWorkspaceService.getTeamOverview();
    }

    @PostMapping("/invite")
    public Map<String, Object> inviteMember(@RequestBody Map<String, String> body, HttpServletRequest request) {
        String email = body != null ? body.get("email") : null;
        String name = body != null ? body.get("name") : null;
        return teamWorkspaceService.inviteMember(email, name, resolveBaseUrl(request));
    }

    @PostMapping("/invitations/{inviteId}/resend")
    public Map<String, Object> resendInvitation(@PathVariable Long inviteId, HttpServletRequest request) {
        return teamWorkspaceService.resendInvitation(inviteId, resolveBaseUrl(request));
    }

    @DeleteMapping("/invitations/{inviteId}")
    public Map<String, Object> cancelInvitation(@PathVariable Long inviteId) {
        return teamWorkspaceService.cancelInvitation(inviteId);
    }

    @DeleteMapping("/members/{memberId}")
    public Map<String, Object> removeMember(@PathVariable Long memberId) {
        return teamWorkspaceService.removeMember(memberId);
    }

    @PostMapping("/leave")
    public Map<String, Object> leaveWorkspace() {
        return teamWorkspaceService.leaveWorkspace();
    }

    @GetMapping(value = "/invitations/review", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> reviewInvitationPage(@RequestParam("token") String token) {
        try {
            Map<String, Object> info = teamWorkspaceService.getInvitationForReview(token);
            String status = String.valueOf(info.get("status"));
            String workspaceName = esc(String.valueOf(info.get("workspaceName")));
            String ownerName = esc(String.valueOf(info.get("ownerName")));
            String ownerEmail = esc(String.valueOf(info.get("ownerEmail")));
            String inviteeName = esc(String.valueOf(info.get("inviteeName")));
            String inviteeEmail = esc(String.valueOf(info.get("inviteeEmail")));

            if (!"PENDING".equals(status)) {
                return ResponseEntity.ok(renderHtmlCard(
                        "Invitation Status: " + esc(status),
                        "#475569",
                        "<p>Hello <strong>" + inviteeName + "</strong>,</p>"
                        + "<p>This invitation to join <strong>" + workspaceName + "</strong> is currently marked as <strong>" + esc(status) + "</strong>.</p>"
                ));
            }

            String body = "<p>Hello <strong>" + inviteeName + "</strong> (<code>" + inviteeEmail + "</code>),</p>"
                    + "<p><strong>" + ownerName + "</strong> (" + ownerEmail + ") has invited you to join the <strong>" + workspaceName + "</strong> Agency workspace on PayFlow Agent.</p>"
                    + "<p style='color:#475569;font-size:14px;'>Click below to approve and activate your team seat:</p>"
                    + "<div style='display:flex;gap:12px;margin-top:22px;'>"
                    + "<form method='post' action='/api/team/invitations/respond' style='margin:0;'>"
                    + "<input type='hidden' name='token' value='" + esc(token) + "'/>"
                    + "<input type='hidden' name='action' value='approve'/>"
                    + "<button type='submit' style='background:#16a34a;color:#fff;border:none;padding:12px 20px;border-radius:8px;font-weight:bold;font-size:15px;cursor:pointer;'>Approve &amp; Join Workspace</button>"
                    + "</form>"
                    + "<form method='post' action='/api/team/invitations/respond' style='margin:0;'>"
                    + "<input type='hidden' name='token' value='" + esc(token) + "'/>"
                    + "<input type='hidden' name='action' value='decline'/>"
                    + "<button type='submit' style='background:#e2e8f0;color:#1e293b;border:none;padding:12px 18px;border-radius:8px;font-weight:bold;font-size:15px;cursor:pointer;'>Decline</button>"
                    + "</form>"
                    + "</div>";

            return ResponseEntity.ok(renderHtmlCard("PayFlow Workspace Invitation", "#2563eb", body));
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(renderHtmlCard("Invitation Unavailable", "#dc2626", "<p>" + esc(e.getReason()) + "</p>"));
        }
    }

    @PostMapping(value = "/invitations/respond", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> respondToInvitation(@RequestParam("token") String token,
                                                      @RequestParam("action") String action) {
        try {
            boolean approve = "approve".equalsIgnoreCase(action);
            Map<String, Object> result = teamWorkspaceService.respondToInvitation(token, approve);
            String status = String.valueOf(result.get("status"));
            String message = esc(String.valueOf(result.get("message")));

            if ("ACTIVE".equals(status)) {
                String tempPass = result.get("temporaryPassword") != null ? String.valueOf(result.get("temporaryPassword")) : null;
                String email = esc(String.valueOf(result.get("inviteeEmail")));
                String extra = tempPass != null
                        ? "<div style='background:#f8fafc;border:1px solid #cbd5e1;border-radius:8px;padding:14px;margin-top:16px;'>"
                          + "<p style='margin:0 0 6px;font-weight:bold;color:#0f172a;'>Your New PayFlow Account Credentials:</p>"
                          + "<p style='margin:4px 0;'>Email: <strong>" + email + "</strong></p>"
                          + "<p style='margin:4px 0;'>Temporary Password: <code style='background:#e2e8f0;padding:2px 6px;border-radius:4px;'>" + esc(tempPass) + "</code></p>"
                          + "</div>"
                        : "<p style='color:#475569;font-size:14px;'>You can now sign in with <strong>" + email + "</strong> to access the shared workspace.</p>";

                return ResponseEntity.ok(renderHtmlCard(
                        "Approved & Added to Team!",
                        "#16a34a",
                        "<p style='font-size:16px;'>" + message + "</p>" + extra
                        + "<p style='margin-top:20px;'><a href='http://localhost:5173' style='background:#2563eb;color:#fff;padding:10px 18px;border-radius:6px;text-decoration:none;font-weight:bold;'>Open PayFlow Console</a></p>"
                ));
            }

            return ResponseEntity.ok(renderHtmlCard("Invitation Declined", "#64748b", "<p>" + message + "</p>"));
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(renderHtmlCard("Could Not Process Invitation", "#dc2626", "<p>" + esc(e.getReason()) + "</p>"));
        }
    }

    private String resolveBaseUrl(HttpServletRequest request) {
        try {
            return ServletUriComponentsBuilder.fromRequestUri(request)
                    .replacePath(null)
                    .build()
                    .toUriString();
        } catch (Exception e) {
            return "http://localhost:8080";
        }
    }

    private String renderHtmlCard(String title, String accentColor, String innerHtml) {
        return "<!doctype html><html><head><meta charset='utf-8'/><meta name='viewport' content='width=device-width,initial-scale=1'/>"
                + "<title>" + esc(title) + "</title></head>"
                + "<body style='margin:0;padding:40px 16px;background:#f1f5f9;font-family:-apple-system,BlinkMacSystemFont,Segoe UI,Roboto,sans-serif;color:#0f172a;'>"
                + "<div style='max-width:520px;margin:0 auto;background:#ffffff;border-radius:12px;box-shadow:0 4px 20px rgba(15,23,42,0.08);overflow:hidden;'>"
                + "<div style='height:6px;background:" + accentColor + ";'></div>"
                + "<div style='padding:28px;'>"
                + "<div style='font-size:13px;font-weight:700;letter-spacing:0.04em;color:#64748b;text-transform:uppercase;margin-bottom:6px;'>PayFlow Agent</div>"
                + "<h1 style='margin:0 0 16px;font-size:22px;color:#0f172a;'>" + esc(title) + "</h1>"
                + innerHtml
                + "</div></div></body></html>";
    }

    private String esc(String val) {
        if (val == null) return "";
        return val.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}