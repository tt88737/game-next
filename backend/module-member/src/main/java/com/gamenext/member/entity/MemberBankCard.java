package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("member_bank_card")
public class MemberBankCard {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String bankName;
    private String accountName;
    private String cardNo;
    private String ifscCode;
    private String accountType;
    private String network;
    private String pixKeyType;
    private String taxId;
    private String walletAccount;
    private Integer isDefault;
    private LocalDateTime createTime;
}
