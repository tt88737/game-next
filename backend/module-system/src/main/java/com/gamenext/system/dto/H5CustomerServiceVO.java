package com.gamenext.system.dto;

public record H5CustomerServiceVO(
        Long id,
        String groupName,
        String serviceName,
        String channelType,
        String contactUrl
) {
}
