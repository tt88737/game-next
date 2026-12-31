package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class KycSubmitReq {

    @NotBlank(message = "真实姓名不能为空")
    @Size(max = 120, message = "真实姓名长度不能超过 120")
    private String realName;

    @NotBlank(message = "证件类型不能为空")
    private String idType; // ID_CARD / PASSPORT / DRIVER_LICENSE

    @NotBlank(message = "证件号码不能为空")
    @Size(min = 4, max = 64, message = "证件号码长度须在 4~64 之间")
    private String idNumber;

    @NotBlank(message = "请上传证件正面照")
    @Size(max = 512, message = "图片地址长度不能超过 512")
    private String frontImageUrl;

    @Size(max = 512, message = "图片地址长度不能超过 512")
    private String backImageUrl;

    @Size(max = 512, message = "图片地址长度不能超过 512")
    private String selfieUrl;
}
