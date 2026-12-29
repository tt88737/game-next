package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OpsDomainCheckRespVO {

    private Long id;

    private String domainUrl;

    private boolean ok;

    private Integer lastCheckOk;

    private Integer httpStatus;

    private String status;

    private String message;

    private LocalDateTime lastCheckTime;
}
