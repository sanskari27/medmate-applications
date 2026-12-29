package in.medmate.pharmacy.domain.teamchat;

import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;

public final class TeamChatRules {

  public static final UUID TEAM_ID = UUID.fromString("00000000-0000-4000-8000-00000000c4a7");

  public static final int BODY_MAX = 4000;
  public static final int FILE_MAX = 10 * 1024 * 1024;
  public static final int NAME_MAX = 80;
  public static final int FILE_NAME_MAX = 200;
  public static final int SEARCH_MAX = 80;

  public static final String FORBIDDEN = "Team Chat is for MedMate staff.";
  public static final String MISSING = "That chat was not found.";
  public static final String EMPTY = "Write a message or attach a file.";
  public static final String BODY_LONG = "A message can be at most 4000 characters.";
  public static final String FILE_LARGE = "A file can be at most 10 MB.";
  public static final String FILE_EMPTY = "That file is empty.";
  public static final String FILE_NAME = "That file name is not valid.";
  public static final String SELF = "You cannot start a chat with yourself.";
  public static final String PERSON = "That person cannot use Team Chat.";
  public static final String GROUP_NAME = "Enter a group name of at most 80 characters.";
  public static final String NOT_SENDER = "Only the sender can change this message.";
  public static final String DELETED = "That message was deleted.";
  public static final String SEARCH = "Enter a search of at most 80 characters.";
  public static final String TEAM_FIXED = "The Team room cannot be changed.";

  private TeamChatRules() {}

  public static void requireUse(Principal principal) {
    if (principal == null || !principal.staff() || !StaffRight.TEAM_CHAT_USE.allows(principal)) {
      throw new Invalid(FORBIDDEN, true);
    }
  }

  public static String body(String raw, boolean file) {
    String text = raw == null ? "" : raw.trim();
    if (text.length() > BODY_MAX) {
      throw new Invalid(BODY_LONG);
    }
    if (text.isEmpty() && !file) {
      throw new Invalid(EMPTY);
    }
    return text;
  }

  public static String fileName(String raw) {
    if (raw == null || raw.isBlank()) {
      throw new Invalid(FILE_NAME);
    }
    String name = raw.replace('\\', '/');
    int slash = name.lastIndexOf('/');
    name = slash < 0 ? name : name.substring(slash + 1);
    name = name.trim();
    if (name.isEmpty() || name.length() > FILE_NAME_MAX || name.equals(".") || name.equals("..")) {
      throw new Invalid(FILE_NAME);
    }
    return name;
  }

  public static void fileSize(int length) {
    if (length <= 0) {
      throw new Invalid(FILE_EMPTY);
    }
    if (length > FILE_MAX) {
      throw new Invalid(FILE_LARGE);
    }
  }

  public static String groupName(String raw) {
    String name = raw == null ? "" : raw.trim();
    if (name.isEmpty() || name.length() > NAME_MAX) {
      throw new Invalid(GROUP_NAME);
    }
    return name;
  }

  public static String search(String raw) {
    String query = raw == null ? "" : raw.trim();
    if (query.isEmpty() || query.length() > SEARCH_MAX) {
      throw new Invalid(SEARCH);
    }
    return query;
  }

  public static void notSelf(UUID me, UUID other) {
    if (me.equals(other)) {
      throw new Invalid(SELF);
    }
  }

  public static void sender(UUID author, UUID me, boolean deleted) {
    if (deleted) {
      throw new Invalid(DELETED);
    }
    if (!author.equals(me)) {
      throw new Invalid(NOT_SENDER, true);
    }
  }

  public static UUID[] pair(UUID a, UUID b) {
    // Postgres UUID order is unsigned bytes; UUID.compareTo is signed.
    return a.toString().compareTo(b.toString()) < 0 ? new UUID[] {a, b} : new UUID[] {b, a};
  }

  public static final class Invalid extends RuntimeException {
    private final boolean forbidden;

    public Invalid(String message) {
      this(message, false);
    }

    public Invalid(String message, boolean forbidden) {
      super(message);
      this.forbidden = forbidden;
    }

    public boolean forbidden() {
      return forbidden;
    }
  }
}
