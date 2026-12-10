package com.estatevista.email;

import org.springframework.web.util.HtmlUtils;

public final class EmailTemplates {
    public enum Action {
        BUYER_ACTIVATION("Activate your EstateVista account", "Confirm your email to activate your buyer account.", "Activate account", "buyer", "72 hours"),
        AGENT_INVITATION("Your EstateVista agent invitation", "Set a password to activate your agent account.", "Accept invitation", "invite", "72 hours"),
        ADMIN_INVITATION("Your EstateVista administrator invitation", "Set a password to activate your administrator account.", "Accept invitation", "invite", "72 hours"),
        PASSWORD_RECOVERY("Reset your EstateVista password", "Choose a new password for your buyer account.", "Reset password", "recovery", "30 minutes"),
        PASSWORD_ESTABLISHMENT("Set your EstateVista password", "Add a password to your Google-linked buyer account.", "Set password", "recovery", "30 minutes");

        private final String subject;
        private final String instruction;
        private final String button;
        private final String route;
        private final String duration;

        Action(String subject, String instruction, String button, String route, String duration) {
            this.subject = subject;
            this.instruction = instruction;
            this.button = button;
            this.route = route;
            this.duration = duration;
        }
    }

    public record Message(String subject, String text, String html) {
        @Override public String toString() { return "EstateVista email message"; }
    }

    private EmailTemplates() {}

    public static Message action(Action action, String name, String origin, String token) {
        String url = origin + "/activate.html?action=" + action.route;
        String notice = "This link expires in " + action.duration + ". If you did not expect this email, you can ignore it.";
        return new Message(action.subject, "Hello " + name + ",\n\n" + action.instruction + "\n" + url
                + "\n\nOne-time code\n" + token + "\n\n" + notice,
                layout(action.subject, """
                        <p style="margin:0 0 10px;">Hello %s,</p>
                        <p style="margin:0 0 20px;">%s</p>
                        <table role="presentation" cellpadding="0" cellspacing="0" border="0" style="margin:0 0 24px;">
                          <tr><td bgcolor="#1E3A2E" style="border-radius:6px;mso-padding-alt:12px 20px;">
                            <a style="display:inline-block;padding:12px 20px;color:#FFFFFF;font-weight:bold;text-decoration:none;mso-padding-alt:0;" href="%s">%s</a>
                          </td></tr>
                        </table>
                        <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0"
                               style="table-layout:fixed;border:1px solid #DDD5C7;border-radius:6px;">
                          <tr><td bgcolor="#FAF8F5" style="padding:16px;border-radius:6px;">
                            <p style="margin:0 0 6px;color:#1E3A2E;font-weight:bold;">One-time code</p>
                            <p style="margin:0 0 8px;font-size:14px;">Paste this code on the EstateVista page.</p>
                            <code style="display:block;color:#1E3A2E;font-family:Consolas,'Courier New',monospace;font-size:14px;font-weight:bold;line-height:1.6;word-break:break-all;overflow-wrap:anywhere;">%s</code>
                          </td></tr>
                        </table>
                        <p style="margin:18px 0 0;color:#6D5C39;font-size:14px;"><strong>Expires in %s.</strong>
                          If you did not expect this email, you can ignore it.</p>
                        """.formatted(escape(name), action.instruction, escape(url), action.button, escape(token), action.duration)));
    }

    public static Message contact(String name, String address, String subject, String message) {
        String heading = "EstateVista contact message";
        return new Message(heading, "From " + name + " <" + address + ">\nTopic " + subject + "\n\n" + message,
                layout(heading, """
                        <p style="margin:0 0 8px;overflow-wrap:anywhere;"><strong>From</strong> %s &lt;%s&gt;</p>
                        <p style="margin:0 0 18px;overflow-wrap:anywhere;"><strong>Topic</strong> %s</p>
                        <div style="padding-top:16px;border-top:1px solid #DDD5C7;white-space:pre-wrap;overflow-wrap:anywhere;">%s</div>
                        """.formatted(escape(name), escape(address), escape(subject), escape(message))));
    }

    private static String layout(String heading, String body) {
        return """
                <!doctype html>
                <html lang="en">
                <head>
                  <meta charset="utf-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1">
                  <title>%s</title>
                </head>
                <body style="margin:0;padding:0;background-color:#FAF8F5;">
                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" bgcolor="#FAF8F5">
                    <tr><td align="center" style="padding:24px 12px;">
                      <!--[if mso]><table role="presentation" width="600" align="center" cellpadding="0" cellspacing="0" border="0"><tr><td><![endif]-->
                      <table role="presentation" width="100%%" align="center" cellpadding="0" cellspacing="0" border="0"
                             style="max-width:600px;table-layout:fixed;">
                        <tr><td bgcolor="#1E3A2E" style="padding:20px 24px;color:#FFFFFF;font: bold 24px Georgia,serif;border-radius:8px 8px 0 0;">
                          EstateVista
                        </td></tr>
                        <tr><td bgcolor="#FFFFFF" style="padding:24px;color:#25382E;font-family:Arial,sans-serif;font-size:16px;line-height:1.55;">
                          <h1 style="margin:0 0 16px;color:#1E3A2E;font-family:Georgia,serif;font-size:26px;line-height:1.25;">%s</h1>
                          %s
                        </td></tr>
                        <tr><td bgcolor="#FAF8F5" style="border-top:1px solid #DDD5C7;padding:16px 24px;color:#6D5C39;font-family:Arial,sans-serif;font-size:13px;line-height:1.5;">
                          This email was sent by EstateVista.
                        </td></tr>
                      </table>
                      <!--[if mso]></td></tr></table><![endif]-->
                    </td></tr>
                  </table>
                </body>
                </html>
                """.formatted(escape(heading), escape(heading), body);
    }

    private static String escape(String value) { return HtmlUtils.htmlEscape(value); }
}
