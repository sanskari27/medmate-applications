package in.medmate.pharmacy.domain.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

public final class DrugParts {

  private DrugParts() {}

  @Embeddable
  public static class Ingredient {
    @Column(nullable = false, columnDefinition = "text")
    private String name;

    @Column(columnDefinition = "text")
    private String strength;

    private BigDecimal amount;

    @Column(columnDefinition = "text")
    private String unit;

    protected Ingredient() {}

    public Ingredient(String name, String strength, BigDecimal amount, String unit) {
      this.name = name;
      this.strength = strength;
      this.amount = amount;
      this.unit = unit;
    }

    public String getName() {
      return name;
    }

    public String getStrength() {
      return strength;
    }

    public BigDecimal getAmount() {
      return amount;
    }

    public String getUnit() {
      return unit;
    }
  }

  @Embeddable
  public static class Safety {
    @Column(nullable = false, columnDefinition = "text")
    private String topic;

    @Column(columnDefinition = "text")
    private String level;

    @Column(columnDefinition = "text")
    private String detail;

    protected Safety() {}

    public Safety(String topic, String level, String detail) {
      this.topic = topic;
      this.level = level;
      this.detail = detail;
    }

    public String getTopic() {
      return topic;
    }

    public String getLevel() {
      return level;
    }

    public String getDetail() {
      return detail;
    }
  }

  @Embeddable
  public static class Fact {
    @Column(nullable = false, columnDefinition = "text")
    private String label;

    @Column(columnDefinition = "text")
    private String value;

    protected Fact() {}

    public Fact(String label, String value) {
      this.label = label;
      this.value = value;
    }

    public String getLabel() {
      return label;
    }

    public String getValue() {
      return value;
    }
  }

  @Embeddable
  public static class Question {
    @Column(nullable = false, columnDefinition = "text")
    private String question;

    @Column(columnDefinition = "text")
    private String answer;

    protected Question() {}

    public Question(String question, String answer) {
      this.question = question;
      this.answer = answer;
    }

    public String getQuestion() {
      return question;
    }

    public String getAnswer() {
      return answer;
    }
  }

  @Embeddable
  public static class Interaction {
    @Column(columnDefinition = "text")
    private String drug;

    @Column(columnDefinition = "text")
    private String route;

    @Column(columnDefinition = "text")
    private String severity;

    @Column(name = "other_product", columnDefinition = "text")
    private String otherProduct;

    @Column(name = "interacts_with", columnDefinition = "text")
    private String interactsWith;

    @Column(columnDefinition = "text")
    private String detail;

    protected Interaction() {}

    public Interaction(
        String drug,
        String route,
        String severity,
        String otherProduct,
        String interactsWith,
        String detail) {
      this.drug = drug;
      this.route = route;
      this.severity = severity;
      this.otherProduct = otherProduct;
      this.interactsWith = interactsWith;
      this.detail = detail;
    }

    public String getDrug() {
      return drug;
    }

    public String getRoute() {
      return route;
    }

    public String getSeverity() {
      return severity;
    }

    public String getOtherProduct() {
      return otherProduct;
    }

    public String getInteractsWith() {
      return interactsWith;
    }

    public String getDetail() {
      return detail;
    }
  }
}
