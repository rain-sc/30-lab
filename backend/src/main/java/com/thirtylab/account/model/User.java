package com.thirtylab.account.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Document("users")
public class User {
  @Id
  private  String id;

  @Indexed(unique = true)
  private String username;

  private String passwordHash;

  private String nickname;

  /** 被後台停用：不能登入。舊資料沒有這個欄位，讀出來是 false；查詢「啟用中」要用 ne(true)，不要用 is(false) */
  private boolean disabled;

  private Instant disabledAt;

  /** 機器人帳號（後台的機器人功能建的，或舊的 tools/bot-players 腳本建、之後被後台接手的）；報表可以排除 */
  private boolean bot;

  @CreatedDate
  private Instant  createdAt;

  @LastModifiedDate
  private Instant  updatedAt;


}
