package org.example.model;

public class Student {

  private int id;                                     // 追加：DBが自動採番する主キー
  private String name;                                // final を外した（MyBatisが後から入れるため）
  private int score;

  public Student() {                                  // 追加：MyBatisがDBの行から組み立てるときに使う
  }

  public Student(String name, int score) {            // 登録時に使う（idはDBが決めるので受け取らない）
    this.name = name;
    this.score = score;
  }

  public int getId() {
    return id;
  }

  public void setId(int id) {                         // 追加：MyBatisが採番されたidを入れる
    this.id = id;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {                  // 追加：MyBatisが使う
    this.name = name;
  }

  public int getScore() {
    return score;
  }

  public void setScore(int score) {
    this.score = score;
  }

  public String toString() {
    return id + ": " + name + " " + score + "点";
  }
}
