package in.medmate.pharmacy.messages;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;

/** A mail server inside the test. It speaks SMTP over a real socket and keeps what it gets. */
public final class FakeSmtp implements AutoCloseable {

  public enum Mood {
    WORKS,
    REFUSES_THE_SIGN_IN,
    REFUSES_THE_SENDER,
    REFUSES_THE_RECEIVER,
    REFUSES_THE_TEXT,
    HANGS_UP
  }

  private final ServerSocket socket;
  private final List<MimeMessage> received = new CopyOnWriteArrayList<>();
  public volatile Mood mood = Mood.WORKS;

  public FakeSmtp() {
    try {
      socket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
    Thread.ofVirtual().start(this::accept);
  }

  public int port() {
    return socket.getLocalPort();
  }

  /** The emails to this address, oldest first. */
  public List<MimeMessage> to(String address) {
    return received.stream().filter(mail -> address.equals(header(mail, "To"))).toList();
  }

  public static String header(MimeMessage mail, String name) {
    try {
      return mail.getHeader(name, null);
    } catch (Exception exception) {
      throw new IllegalStateException(exception);
    }
  }

  /** The text with the line ends of a mail turned back into those of the server. */
  public static String text(MimeMessage mail) {
    try {
      return mail.getContent().toString().replace("\r\n", "\n");
    } catch (Exception exception) {
      throw new IllegalStateException(exception);
    }
  }

  private void accept() {
    while (!socket.isClosed()) {
      try {
        Socket client = socket.accept();
        Thread.ofVirtual().start(() -> talk(client));
      } catch (IOException closed) {
        return;
      }
    }
  }

  private void talk(Socket client) {
    try (client) {
      if (mood == Mood.HANGS_UP) {
        return;
      }
      BufferedReader in =
          new BufferedReader(
              new InputStreamReader(client.getInputStream(), StandardCharsets.ISO_8859_1));
      answer(client, "220 test");
      for (String line = in.readLine(); line != null; line = in.readLine()) {
        switch (line.split("[ :]")[0].toUpperCase()) {
          case "EHLO" -> answer(client, "250-test\r\n250 AUTH PLAIN");
          case "AUTH" ->
              answer(client, mood == Mood.REFUSES_THE_SIGN_IN ? "535 no" : "235 welcome");
          case "MAIL" ->
              answer(client, mood == Mood.REFUSES_THE_SENDER ? "550 not yours" : "250 ok");
          case "RCPT" ->
              answer(client, mood == Mood.REFUSES_THE_RECEIVER ? "550 unknown" : "250 ok");
          case "DATA" -> {
            if (mood == Mood.REFUSES_THE_TEXT) {
              answer(client, "554 not this one");
              continue;
            }
            answer(client, "354 go on");
            received.add(data(in));
            answer(client, "250 taken");
          }
          case "QUIT" -> {
            answer(client, "221 bye");
            return;
          }
          default -> answer(client, "250 ok");
        }
      }
    } catch (Exception gone) {
      // The client went away. The test sees that no email arrived.
    }
  }

  private static MimeMessage data(BufferedReader in) throws Exception {
    StringBuilder text = new StringBuilder();
    for (String line = in.readLine(); !".".equals(line); line = in.readLine()) {
      text.append(line.startsWith(".") ? line.substring(1) : line).append("\r\n");
    }
    return new MimeMessage(
        Session.getInstance(new Properties()),
        new ByteArrayInputStream(text.toString().getBytes(StandardCharsets.ISO_8859_1)));
  }

  private static void answer(Socket client, String line) throws IOException {
    client.getOutputStream().write((line + "\r\n").getBytes(StandardCharsets.ISO_8859_1));
    client.getOutputStream().flush();
  }

  @Override
  public void close() {
    try {
      socket.close();
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }
}
