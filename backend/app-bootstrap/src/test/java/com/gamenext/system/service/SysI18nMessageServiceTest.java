package com.gamenext.system.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.system.dto.SysI18nImportReq;
import com.gamenext.system.dto.SysI18nMessageSaveReq;
import com.gamenext.system.entity.SysI18nMessage;
import com.gamenext.system.mapper.SysI18nMessageMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SysI18nMessageServiceTest {

    private SysI18nMessageMapper mapper;
    private SysI18nMessageService service;

    @BeforeEach
    void setUp() {
        mapper = mock(SysI18nMessageMapper.class);
        service = new SysI18nMessageService(mapper, new ObjectMapper());
    }

    @Test
    void buildsMultiLocaleBundlesAndExportsPtBr() {
        SysI18nMessage m = new SysI18nMessage();
        m.setId(1L);
        m.setMsgKey("home.brandTag");
        m.setZhCn("尊享娱乐平台");
        m.setEnUs("Premium Gaming");
        m.setTranslationsJson("{\"pt-BR\":\"Entretenimento Premium\",\"vi-VN\":\"Giải trí cao cấp\"}");
        when(mapper.selectList(any())).thenReturn(List.of(m));

        Map<String, Map<String, String>> bundles = service.getAllLocaleBundles(List.of("zh-CN", "en-US", "pt-BR"));
        assertEquals("尊享娱乐平台", bundles.get("zh-CN").get("home.brandTag"));
        assertEquals("Premium Gaming", bundles.get("en-US").get("home.brandTag"));
        assertEquals("Entretenimento Premium", bundles.get("pt-BR").get("home.brandTag"));
        assertFalse(bundles.containsKey("vi-VN"));

        Map<String, String> ptExport = service.exportLocaleJson("pt-BR");
        assertEquals("Entretenimento Premium", ptExport.get("home.brandTag"));
    }

    @Test
    void validatesLocaleCodeAndImportsBatchEntries() {
        when(mapper.selectOne(any())).thenReturn(null);
        SysI18nImportReq req = new SysI18nImportReq();
        req.setLocale("vi-VN");
        req.setModuleName("home");
        req.setEntries(Map.of("home.welcome", "Chào mừng"));
        Map<String, Object> summary = service.importLocaleJson(req);
        assertEquals(1, summary.get("created"));
        assertEquals(1, summary.get("imported"));
        verify(mapper, times(1)).insert(any(SysI18nMessage.class));

        SysI18nMessageSaveReq bad = new SysI18nMessageSaveReq();
        bad.setMsgKey("home.bad");
        bad.setTranslations(Map.of("../evil", "x"));
        assertThrows(BizException.class, () -> service.save(bad));
    }
}
