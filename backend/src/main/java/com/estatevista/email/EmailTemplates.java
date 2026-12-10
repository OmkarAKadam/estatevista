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
                layout(action.subject, "<p>Hello " + escape(name) + ",</p><p>" + action.instruction + "</p>"
                        + "<p><a style=\"display:inline-block;background:#214e3c;color:#fff;padding:12px 18px;\""
                        + " href=\"" + escape(url) + "\">" + action.button + "</a></p>"
                        + "<p>Paste this one-time code on the EstateVista page.</p><p><code style=\"overflow-wrap:anywhere\">"
                        + escape(token) + "</code></p><p>" + notice + "</p>"));
    }

    public static Message contact(String name, String address, String subject, String message) {
        String heading = "EstateVista contact message";
        return new Message(heading, "From " + name + " <" + address + ">\nTopic " + subject + "\n\n" + message,
                layout(heading, "<p>From " + escape(name) + " &lt;" + escape(address)
                        + "&gt;</p><p>Topic " + escape(subject) + "</p><div style=\"white-space:pre-wrap;overflow-wrap:anywhere\">"
                        + escape(message) + "</div>"));
    }

    private static String layout(String heading, String body) {
        return "<!doctype html><html lang=\"en\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<body style=\"margin:0;background:#f4f5ef;color:#20342a;font:16px/1.55 Arial,sans-serif\">"
                + "<main style=\"margin:24px auto;max-width:540px;background:#fff;padding:24px\">"
                + "<p style=\"color:#214e3c;font-weight:bold\">EstateVista</p><h1 style=\"font-size:24px\">"
                + escape(heading) + "</h1>" + body + "</main></body></html>";
    }

    private static String escape(String value) { return HtmlUtils.htmlEscape(value); }
}
