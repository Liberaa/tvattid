package se.tvattid.demo;

import java.util.List;

/** The public demo's accounts. The login page offers them as one-click buttons. */
public final class DemoAccounts {

    public static final String PASSWORD = "tvatt-demo";

    public static final Account RESIDENT =
            new Account("anna.lindqvist@brflonnen.test", "Anna Lindqvist", "1103", false, "Boende i lgh 1103");
    public static final Account BOARD =
            new Account("karin.berg@brflonnen.test", "Karin Berg", "1001", true, "Styrelsen, lgh 1001");

    public static final List<Account> ALL = List.of(RESIDENT, BOARD);

    private DemoAccounts() {
    }

    public record Account(String email, String name, String apartment, boolean board, String label) {

        public String password() {
            return PASSWORD;
        }
    }
}
