package com.gamenext.activity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class MemberAddressSaveReq {

    private Long id;

    @NotBlank(message = "收货人姓名不能为空")
    @Size(max = 64, message = "收货人姓名长度不能超过64")
    private String receiverName;

    @NotBlank(message = "收货人电话不能为空")
    @Size(max = 32, message = "收货人电话长度不能超过32")
    private String receiverPhone;

    @NotBlank(message = "详细地址不能为空")
    @Size(max = 255, message = "详细地址长度不能超过255")
    private String detailAddress;

    private Integer isDefault;
}
