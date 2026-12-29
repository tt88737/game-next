package com.gamenext.activity.controller;

import com.gamenext.activity.dto.AdminMallProductVO;
import com.gamenext.activity.dto.MallProductCreateReq;
import com.gamenext.activity.service.MallService;
import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/mall")
@RequiredArgsConstructor
public class AdminMallController {

    private final MallService mallService;

    @PreAuthorize("@perm.has('mall:manage:list')")
    @GetMapping("/products")
    public Result<PageResult<AdminMallProductVO>> products(@Valid PageQuery query,
                                                         @RequestParam(value = "kind", required = false) Integer kind,
                                                         @RequestParam(value = "title", required = false) String title,
                                                         @RequestParam(value = "status", required = false) Integer status) {
        return Result.ok(mallService.pageAdminProducts(query, kind, title, status));
    }

    @PreAuthorize("@perm.has('mall:manage:save')")
    @PostMapping("/products/create")
    public Result<AdminMallProductVO> createProduct(@Valid @RequestBody MallProductCreateReq req) {
        return Result.ok(mallService.createProduct(req));
    }

    @PreAuthorize("@perm.has('mall:manage:list')")
    @GetMapping("/orders")
    public Result<PageResult<Map<String, Object>>> orders(@Valid PageQuery query,
                                                        @RequestParam(value = "userId", required = false) Long userId,
                                                        @RequestParam(value = "kind", required = false) Integer kind) {
        return Result.ok(mallService.pageAdminOrders(query, userId, kind));
    }

    @PreAuthorize("@perm.has('mall:manage:save')")
    @PostMapping("/orders/{id}/ship")
    public Result<Void> shipOrder(@PathVariable("id") Long id) {
        mallService.shipOrder(id);
        return Result.ok();
    }
}
