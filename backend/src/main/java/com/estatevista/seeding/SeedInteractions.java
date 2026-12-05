package com.estatevista.seeding;

import java.util.List;
import java.util.Locale;

final class SeedInteractions {

    static final String ADMIN_FIRST = "Vikram";
    static final String ADMIN_LAST = "Desai";
    static final String AGENT_FIRST = "Rohan";
    static final String AGENT_LAST = "Shah";
    static final String BUYER_FIRST = "Aarav";
    static final String BUYER_LAST = "Mehta";
    static final String AGENCY = "Copperleaf Property Advisory";
    static final String BIO = "Rohan helps families compare homes and small businesses shortlist premises "
            + "by layout, access and running costs. This is a fictional EstateVista demonstration profile.";

    private static final List<Exchange> SALE = List.of(
            new Exchange("Is the %s in %s still being offered for sale?",
                    "Thanks for getting in touch. I can check the seller's latest position before we plan a visit."),
            new Exchange("Could I arrange a Saturday visit? I'd like to see how much daylight the living area gets.",
                    "Saturday morning would be a good time to judge the light. I can ask about an 11 AM slot."),
            new Exchange("Could you confirm the parking arrangement and whether it is recorded in the sale documents?",
                    "I'll ask for the parking allocation and check how it is shown in the draft paperwork."),
            new Exchange("What would I need to budget for maintenance each month?",
                    "I will request the latest maintenance statement and check for any separate charges."),
            new Exchange("Could you send the floor plan before I travel?",
                    "I'll look for a copy with the room dimensions so you can compare it with your shortlist."),
            new Exchange("Is the owner open to an offer, and how soon could they hand over possession?",
                    "I can share an offer and ask the owner to confirm their preferred handover window."),
            new Exchange("What documents would be available for my solicitor to review?",
                    "I can ask for the title and approval documents and arrange for your solicitor to review them."),
            new Exchange("Thanks. Please send the viewing details when the owner confirms.",
                    "Of course. I'll send the meeting point once the owner confirms access."));

    private static final List<Exchange> RENT = List.of(
            new Exchange("I'm considering the %s in %s. May I check when it could be viewed?",
                    "Thanks, Aarav. I can check the viewing schedule and ask the owner about a move-in date."),
            new Exchange("Does the monthly rent include maintenance, and what deposit is the owner asking for?",
                    "I'll request a breakdown so the rent, maintenance and refundable deposit are clear."),
            new Exchange("Could you confirm which furniture and appliances come with the home?",
                    "I can ask for a written inventory so we can check it against the rooms during the viewing."),
            new Exchange("Is a one-year agreement possible? My current agreement ends next month.",
                    "I'll ask about a 12-month term and the earliest realistic handover date."),
            new Exchange("Is the parking space included in the rent?",
                    "I will confirm the parking allocation and ask for it to be included in the agreement."),
            new Exchange("Could we see the place in the early evening to judge noise from the road?",
                    "I'll ask about an early evening viewing and confirm where to meet."),
            new Exchange("Can I see a draft agreement before paying a token amount?",
                    "I can request a draft so you can review the terms and payment schedule first."),
            new Exchange("That helps. Let me know when the viewing is confirmed.",
                    "I'll follow up once the owner confirms the viewing and the inventory."));

    private SeedInteractions() {
    }

    static Note inquiry(PropertySpec spec, int index) {
        List<Exchange> exchange = scenario(spec);
        String context = propertyContext(spec);
        int question = index % 6;
        String body = question == 0 ? opening(spec, exchange) : exchange.get(question).buyer();
        return new Note(switch (question) {
            case 0 -> "Availability of the " + context;
            case 1 -> "Terms and viewing for the " + context;
            case 2 -> "Property details for the " + context;
            case 3 -> "Running costs and access for the " + context;
            case 4 -> "Layout and access for the " + context;
            default -> "Next steps for the " + context;
        }, question == 0 ? body : "Hello, I'm interested in the " + context + ". " + body);
    }

    static String buyerMessage(PropertySpec spec, int turn) {
        List<Exchange> exchange = scenario(spec);
        if (turn >= exchange.size()) {
            return "Please keep me posted here when you hear back.";
        }
        return turn == 0 ? opening(spec, exchange) : exchange.get(turn).buyer();
    }

    static String agentOpening(PropertySpec spec) {
        return "Hello, I'm Rohan Shah, the agent for the " + propertyContext(spec)
                + ". Let me know what you would like to find out before viewing.";
    }

    static String agentReply(PropertySpec spec, int turn) {
        List<Exchange> exchange = scenario(spec);
        return turn < exchange.size() ? exchange.get(turn).agent()
                : "I'll leave an update here as soon as I have the details.";
    }

    static Note notification(PropertySpec spec, boolean toBuyer) {
        String sender = toBuyer ? AGENT_FIRST + " " + AGENT_LAST : BUYER_FIRST + " " + BUYER_LAST;
        return new Note("New message from " + sender, sender + " sent a message about " + spec.title() + ".");
    }

    private static String propertyContext(PropertySpec spec) {
        return spec.subtype().toLowerCase(Locale.ROOT) + " in " + spec.locality();
    }

    private static String opening(PropertySpec spec, List<Exchange> exchange) {
        return exchange.get(0).buyer().formatted(spec.subtype().toLowerCase(Locale.ROOT), spec.locality());
    }

    private static List<Exchange> scenario(PropertySpec spec) {
        boolean rent = "RENT".equals(spec.listingType());
        if (spec.category().equals(SeedPlan.CATEGORY_RESIDENTIAL)) {
            return rent ? RENT : SALE;
        }
        return List.of(
                new Exchange("I'd like to discuss the %s in %s. Is it still being marketed?",
                        "I can check availability and ask the owner about your requirements."),
                new Exchange("Would it suit " + spec.details().suitableFor().toLowerCase(Locale.ROOT)
                        + "? That's the use I am considering.",
                        "It is presented for that use. I'll ask for the approved use records so you can review them."),
                new Exchange(rent ? "Would the owner consider a three-year lease, and what deposit would be required?"
                                : "Is there room to discuss the asking price? I'd also like to check the title documents.",
                        rent ? "I will confirm the deposit, lease term and any rent escalation with the owner."
                                : "I can pass along an offer and request the documents for your adviser to review."),
                new Exchange("Could we visit on a weekday and look at the approach from the main road?",
                        "I can check for a morning slot so you have time to look at access as well as the site."),
                new Exchange(spec.subtype().equals("Commercial Plot")
                                ? "Could you share the boundary survey and frontage dimensions?"
                                : "Could you share a measured plan and details of parking or service access?",
                        "I'll request the measured plan and check which access arrangements are included."),
                new Exchange(rent ? "Are there separate maintenance or common-area charges?"
                                : "What would the proposed handover timeline look like?",
                        "I'll ask the owner for a written breakdown so you can compare the terms."),
                new Exchange("Could my colleague join the viewing? They handle operations for us.",
                        "Yes, I'll include both of you when I request the viewing."),
                new Exchange("Thanks. Please send the address and meeting point once the visit is confirmed.",
                        "I'll send the meeting point when the owner confirms access."));
    }

    record Note(String title, String body) {
    }

    private record Exchange(String buyer, String agent) {
    }
}
