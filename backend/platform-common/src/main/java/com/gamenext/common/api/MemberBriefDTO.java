package com.gamenext.common.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 会员基础信息契约 DTO。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MemberBriefDTO {

    private Long id;
    private String account;
    private String nickname;
    private Integer status;
}
