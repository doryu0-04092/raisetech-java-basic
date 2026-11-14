package com.raisetech.studentmanagement.model;

import lombok.Getter;
import lombok.Setter;

/**
 * 受講生情報。students テーブルの1行に対応する。
 */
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
  private Boolean isDeleted; // 削除フラグ（論理削除）← boolean ではなく Boolean。理由は下記
}

// isDeleted を primitive の boolean にすると Lombok のゲッターが isDeleted() になり、
// JavaBean の規約上のプロパティ名が "deleted" に変わる。
// その結果 MyBatis（is_deleted → isDeleted を探す）と Jackson（"deleted" を出力する）と
// Thymeleaf（${...isDeleted} で探す）で名前が食い違い、どれもエラーを出さずに値が欠落する。
// Boolean（ラッパー型）にすると getIsDeleted() が生成され、3者すべてが isDeleted で一致する。
