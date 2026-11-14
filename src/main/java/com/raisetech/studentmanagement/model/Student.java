package com.raisetech.studentmanagement.model;

import lombok.Getter;
import lombok.Setter;
// 下の「省略しているアノテーション」を有効にする場合は、対応する import も一緒に戻す。
// import lombok.Data;
// import lombok.NoArgsConstructor;

/**
 * 受講生情報。students テーブルの1行に対応する。
 *
 * <p>MyBatis がこのクラスにDBの値を詰め、Jackson がこのクラスをJSONに変換する。
 * どちらもゲッター・セッターの名前を頼りに項目を探すため、
 * フィールド名を変えるとJSONのキーもDBとの対応も同時に変わる。
 */
// @Data
// ↑ @Getter + @Setter + @ToString + @EqualsAndHashCode + @RequiredArgsConstructor をまとめたもの。
//   必要なのはゲッターとセッターだけで、@EqualsAndHashCode が入ると
//   全フィールドで同一性を判定する挙動が付いてしまうため、2つを個別に指定している。
//
// @NoArgsConstructor
// ↑ 引数なしコンストラクタ。他のコンストラクタを定義していない間はコンパイラが
//   自動で作るため省略している。MyBatis と Jackson はこれでインスタンスを作ってから
//   セッターで値を入れるので、引数ありのコンストラクタを追加する場合は
//   このアノテーションを明示しないと動かなくなる。
@Getter
@Setter
public class Student {

  private String id;         // ID（UUID）
  private String name;       // 名前（フルネーム）
  private String kanaName;   // フリガナ   ← DBの kana_name
  private String nickname;   // ニックネーム
  private String email;      // メールアドレス
  private String area;       // 住んでる地域（市区町村）
  private Integer age;       // 年齢（NULL許容カラムのため int ではなく Integer）
  private String gender;     // 性別（男性／女性／その他）
  private String remark;     // 備考

  // ↓ boolean ではなく Boolean（ラッパー型）にしている。理由:
  //
  // primitive の boolean にすると Lombok のゲッターが isDeleted() になり、
  // JavaBean の規約上のプロパティ名が "deleted" に変わる。
  // その結果、名前を探す3者の間で食い違いが起きる。
  //
  //   MyBatis （is_deleted → isDeleted を探す）        → isDeleted
  //   Jackson （JSONのキーをプロパティ名から決める）    → deleted   ← ずれる
  //   Thymeleaf（${...isDeleted} で探す）               → isDeleted
  //
  // どれもエラーを出さずに値が欠落する。
  // Boolean にすると getIsDeleted() が生成され、3者すべてが isDeleted で一致する。
  //
  // 現時点で実際に影響するのは MyBatis と Jackson の2者。
  // Thymeleaf は REST 化によってテンプレートが使われなくなったため経路としては止まっているが、
  // templates/ は残してあり、同じ規約で名前を探す点は変わらない。
  private Boolean isDeleted; // 削除フラグ（論理削除）
}
