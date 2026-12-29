package com.gamenext.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.activity.dto.AdminMallProductVO;
import com.gamenext.activity.dto.H5MallProductVO;
import com.gamenext.activity.dto.MallExchangeReq;
import com.gamenext.activity.dto.MallOrderVO;
import com.gamenext.activity.dto.MallPointsRecordVO;
import com.gamenext.activity.dto.MallProductCreateReq;
import com.gamenext.activity.dto.MallRaffleBuyReq;
import com.gamenext.activity.dto.MallScoreLedgerVO;
import com.gamenext.activity.dto.MemberAddressSaveReq;
import com.gamenext.activity.dto.MemberAddressVO;
import com.gamenext.activity.entity.MallOrder;
import com.gamenext.activity.entity.MallProduct;
import com.gamenext.activity.entity.MallScoreAccount;
import com.gamenext.activity.entity.MallScoreLedger;
import com.gamenext.activity.entity.MemberAddress;
import com.gamenext.activity.mapper.MallOrderMapper;
import com.gamenext.activity.mapper.MallProductMapper;
import com.gamenext.activity.mapper.MallScoreAccountMapper;
import com.gamenext.activity.mapper.MallScoreLedgerMapper;
import com.gamenext.activity.mapper.MemberAddressMapper;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class MallService {

    public static final int KIND_EXCHANGE = 1;
    public static final int KIND_RAFFLE = 2;

    private final MallScoreAccountMapper scoreAccountMapper;
    private final MallScoreLedgerMapper scoreLedgerMapper;
    private final MallProductMapper productMapper;
    private final MallOrderMapper orderMapper;
    private final MemberAddressMapper memberAddressMapper;
    private final WalletMutationApi walletMutationApi;
    private final MemberQueryApi memberQueryApi;

    public Map<String, Object> getMyScoreAccount() {
        Long userId = SecurityUtils.getCurrentUserId();
        MallScoreAccount account = scoreAccountMapper.selectById(userId);
        List<MallScoreLedgerVO> ledgers = scoreLedgerMapper.selectList(
                new LambdaQueryWrapper<MallScoreLedger>()
                        .eq(MallScoreLedger::getUserId, userId)
                        .orderByDesc(MallScoreLedger::getId)
                        .last("LIMIT 20")
        ).stream().map(this::toLedgerVO).toList();
        return Map.of(
                "userId", userId,
                "score", account != null ? account.getScore() : 0L,
                "totalEarned", account != null ? account.getTotalEarned() : 0L,
                "ledgers", ledgers
        );
    }

    public List<H5MallProductVO> listH5Products(Integer kind, Integer status) {
        return productMapper.selectList(
                new LambdaQueryWrapper<MallProduct>()
                        .eq(kind != null, MallProduct::getKind, kind)
                        .eq(status != null, MallProduct::getStatus, status)
                        .orderByDesc(MallProduct::getId)
        ).stream().map(this::toH5ProductVO).toList();
    }

    public PageResult<AdminMallProductVO> pageAdminProducts(PageQuery query, Integer kind, String title, Integer status) {
        Page<MallProduct> page = productMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<MallProduct>()
                        .eq(kind != null, MallProduct::getKind, kind)
                        .like(StringUtils.hasText(title), MallProduct::getTitle,
                                title == null ? null : title.trim())
                        .eq(status != null, MallProduct::getStatus, status)
                        .orderByDesc(MallProduct::getId)
        );
        List<AdminMallProductVO> vos = page.getRecords().stream().map(this::toAdminProductVO).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public MallOrderVO exchange(MallExchangeReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        int qty = req.getQuantity() != null ? req.getQuantity() : 1;
        MallProduct product = productMapper.selectById(req.getProductId());
        if (product == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "商品不存在");
        }
        if (!Objects.equals(product.getKind(), KIND_EXCHANGE) || !Objects.equals(product.getStatus(), 0)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "商品不可兑换或已下架");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int stockUpdated = productMapper.deductStockIfSufficient(product.getId(), qty, now);
        if (stockUpdated != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "商品库存不足");
        }

        long totalCost = product.getScoreCost() * qty;
        int scoreUpdated = scoreAccountMapper.deductScoreIfSufficient(userId, totalCost, now);
        if (scoreUpdated != 1) {
            throw new BizException(ErrorCode.INSUFFICIENT_BALANCE, "可用积分不足");
        }

        String orderNo = ActivityNoGenerator.nextNo("MORD");
        MallScoreAccount latestAcc = scoreAccountMapper.selectById(userId);
        appendScoreLedger(userId, "EXCHANGE", orderNo, -totalCost,
                latestAcc != null ? latestAcc.getScore() : 0L,
                "积分兑换：" + product.getTitle(), now);

        MallOrder order = new MallOrder();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setProductId(product.getId());
        order.setProductTitle(product.getTitle());
        order.setKind(KIND_EXCHANGE);
        order.setScoreSpent(totalCost);
        order.setQuantity(qty);
        order.setTicketCodes("");
        order.setReceiverInfo(StringUtils.hasText(req.getReceiverInfo()) ? req.getReceiverInfo().trim() : "");
        order.setStatus(0); // 待发货
        order.setCreateTime(now);
        order.setUpdateTime(now);
        orderMapper.insert(order);
        return toOrderVO(order);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> buyRaffle(MallRaffleBuyReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        int qty = req.getQuantity() != null ? req.getQuantity() : 1;
        MallProduct product = productMapper.selectById(req.getProductId());
        if (product == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "夺宝活动不存在");
        }
        if (!Objects.equals(product.getKind(), KIND_RAFFLE) || !Objects.equals(product.getStatus(), 0)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "夺宝活动已开奖或未上架");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        long totalCost = product.getScoreCost() * qty;
        int scoreUpdated = scoreAccountMapper.deductScoreIfSufficient(userId, totalCost, now);
        if (scoreUpdated != 1) {
            throw new BizException(ErrorCode.INSUFFICIENT_BALANCE, "可用积分不足");
        }

        int soldUpdated = productMapper.addSoldNumIfAvailable(product.getId(), qty, now);
        if (soldUpdated != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "夺宝剩余份数不足或已满额");
        }

        MallProduct latestProduct = productMapper.selectById(product.getId());
        int endNo = latestProduct.getSoldNum();
        int startNo = endNo - qty + 1;
        List<String> codes = new ArrayList<>(qty);
        for (int i = startNo; i <= endNo; i++) {
            codes.add(String.valueOf(10000 + i));
        }
        String ticketCodes = String.join(",", codes);

        String orderNo = ActivityNoGenerator.nextNo("RFL");
        MallScoreAccount latestAcc = scoreAccountMapper.selectById(userId);
        appendScoreLedger(userId, "RAFFLE", orderNo, -totalCost,
                latestAcc != null ? latestAcc.getScore() : 0L,
                "积分夺宝：" + product.getTitle() + " (" + qty + "份)", now);

        MallOrder order = new MallOrder();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setProductId(product.getId());
        order.setProductTitle(product.getTitle());
        order.setKind(KIND_RAFFLE);
        order.setScoreSpent(totalCost);
        order.setQuantity(qty);
        order.setTicketCodes(ticketCodes);
        order.setReceiverInfo("");
        order.setStatus(0); // 待开奖
        order.setCreateTime(now);
        order.setUpdateTime(now);
        orderMapper.insert(order);

        boolean drawn = false;
        String winCode = null;
        Long winnerUserId = null;

        if (latestProduct.getSoldNum() >= latestProduct.getTaskNum()) {
            DrawResult drawResult = tryDrawRaffle(latestProduct, now);
            if (drawResult != null) {
                drawn = true;
                winCode = drawResult.winCode();
                winnerUserId = drawResult.winnerUserId();
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("orderNo", orderNo);
        res.put("ticketCodes", codes);
        res.put("soldNum", latestProduct.getSoldNum());
        res.put("taskNum", latestProduct.getTaskNum());
        res.put("drawn", drawn);
        res.put("winCode", winCode);
        res.put("winnerUserId", winnerUserId);
        return res;
    }

    private record DrawResult(String winCode, Long winnerUserId) {}

    private DrawResult tryDrawRaffle(MallProduct product, LocalDateTime now) {
        List<MallOrder> orders = orderMapper.selectList(
                new LambdaQueryWrapper<MallOrder>()
                        .eq(MallOrder::getProductId, product.getId())
                        .eq(MallOrder::getKind, KIND_RAFFLE)
                        .orderByAsc(MallOrder::getId)
        );
        if (orders.isEmpty()) {
            return null;
        }

        Map<String, Long> codeToUser = new LinkedHashMap<>();
        List<String> allCodes = new ArrayList<>();
        for (MallOrder o : orders) {
            if (!StringUtils.hasText(o.getTicketCodes())) {
                continue;
            }
            for (String code : o.getTicketCodes().split(",")) {
                String c = code.trim();
                if (!c.isEmpty()) {
                    codeToUser.put(c, o.getUserId());
                    allCodes.add(c);
                }
            }
        }
        if (allCodes.isEmpty()) {
            return null;
        }

        String winCode;
        if (StringUtils.hasText(product.getPresetCode()) && codeToUser.containsKey(product.getPresetCode().trim())) {
            winCode = product.getPresetCode().trim();
        } else {
            winCode = allCodes.get(ThreadLocalRandom.current().nextInt(allCodes.size()));
        }
        Long winnerUserId = codeToUser.get(winCode);

        int updated = productMapper.markRaffleDrawnIfOpen(product.getId(), winCode, winnerUserId, now);
        if (updated != 1) {
            return null;
        }

        for (MallOrder o : orders) {
            boolean isWinner = Arrays.stream(o.getTicketCodes().split(","))
                    .map(String::trim)
                    .anyMatch(winCode::equals);
            orderMapper.settleRaffleOrder(o.getId(), isWinner ? 1 : 2, now);
        }

        if (product.getPrizeCash() != null && product.getPrizeCash().compareTo(BigDecimal.ZERO) > 0) {
            walletMutationApi.creditBonus(
                    winnerUserId,
                    "MALL_RAFFLE_PRIZE",
                    "RAFFLE-" + product.getId(),
                    product.getPrizeCash(),
                    BigDecimal.ONE,
                    "积分夺宝中奖奖金：" + product.getTitle()
            );
        }

        // 自动开启下一期同类夺宝活动，确保商城始终有可参与期次
        MallProduct nextRound = new MallProduct();
        nextRound.setTitle(nextRaffleTitle(product.getTitle()));
        nextRound.setKind(KIND_RAFFLE);
        nextRound.setCoverUrl(product.getCoverUrl());
        nextRound.setScoreCost(product.getScoreCost());
        nextRound.setStock(product.getStock() != null ? product.getStock() : 1);
        nextRound.setTaskNum(product.getTaskNum());
        nextRound.setSoldNum(0);
        nextRound.setPrizeCash(product.getPrizeCash());
        nextRound.setPresetCode(null);
        nextRound.setWinCode(null);
        nextRound.setWinnerUserId(null);
        nextRound.setStatus(0);
        nextRound.setCreateTime(now);
        nextRound.setUpdateTime(now);
        productMapper.insert(nextRound);

        return new DrawResult(winCode, winnerUserId);
    }

    private static final Pattern RAFFLE_ROUND_PATTERN = Pattern.compile("[（(]第(\\d+)期[）)]");

    private String nextRaffleTitle(String title) {
        if (!StringUtils.hasText(title)) {
            return "幸运夺宝（新一期）";
        }
        Matcher matcher = RAFFLE_ROUND_PATTERN.matcher(title);
        if (matcher.find()) {
            long nextIssue = Long.parseLong(matcher.group(1)) + 1L;
            return matcher.replaceFirst("（第" + nextIssue + "期）");
        }
        if (title.endsWith("（新一期）")) {
            return title;
        }
        return title + "（新一期）";
    }

    public PageResult<Map<String, Object>> pageH5Orders(PageQuery query, Integer kind) {
        return pageOrdersInternal(query, SecurityUtils.getCurrentUserId(), kind, false);
    }

    public PageResult<Map<String, Object>> pageAdminOrders(PageQuery query, Long userId, Integer kind) {
        return pageOrdersInternal(query, userId, kind, true);
    }

    @Transactional(rollbackFor = Exception.class)
    public AdminMallProductVO createProduct(MallProductCreateReq req) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        MallProduct product = new MallProduct();
        product.setTitle(req.getTitle().trim());
        product.setKind(req.getKind());
        product.setCoverUrl(req.getCoverUrl() == null ? "" : req.getCoverUrl().trim());
        product.setScoreCost(req.getScoreCost());
        product.setStock(req.getStock() != null ? req.getStock() : 0);
        product.setTaskNum(req.getTaskNum() != null ? req.getTaskNum() : 0);
        product.setSoldNum(0);
        product.setPrizeCash(req.getPrizeCash() != null ? req.getPrizeCash() : BigDecimal.ZERO);
        product.setPresetCode(StringUtils.hasText(req.getPresetCode()) ? req.getPresetCode().trim() : null);
        product.setStatus(0);
        product.setCreateTime(now);
        product.setUpdateTime(now);
        productMapper.insert(product);
        return toAdminProductVO(product);
    }

    private H5MallProductVO toH5ProductVO(MallProduct p) {
        H5MallProductVO vo = new H5MallProductVO();
        vo.setId(p.getId());
        vo.setTitle(p.getTitle());
        vo.setKind(p.getKind());
        vo.setCoverUrl(p.getCoverUrl());
        vo.setScoreCost(p.getScoreCost());
        vo.setStock(p.getStock());
        vo.setTaskNum(p.getTaskNum());
        vo.setSoldNum(p.getSoldNum());
        vo.setPrizeCash(p.getPrizeCash());
        vo.setWinCode(p.getWinCode());
        vo.setWinnerUserId(p.getWinnerUserId());
        vo.setStatus(p.getStatus());
        vo.setCreateTime(p.getCreateTime());
        return vo;
    }

    private AdminMallProductVO toAdminProductVO(MallProduct p) {
        AdminMallProductVO vo = new AdminMallProductVO();
        vo.setId(p.getId());
        vo.setTitle(p.getTitle());
        vo.setKind(p.getKind());
        vo.setCoverUrl(p.getCoverUrl());
        vo.setScoreCost(p.getScoreCost());
        vo.setStock(p.getStock());
        vo.setTaskNum(p.getTaskNum());
        vo.setSoldNum(p.getSoldNum());
        vo.setPrizeCash(p.getPrizeCash());
        vo.setPresetCode(p.getPresetCode());
        vo.setWinCode(p.getWinCode());
        vo.setWinnerUserId(p.getWinnerUserId());
        vo.setStatus(p.getStatus());
        vo.setCreateTime(p.getCreateTime());
        vo.setUpdateTime(p.getUpdateTime());
        return vo;
    }

    private MallOrderVO toOrderVO(MallOrder o) {
        MallOrderVO vo = new MallOrderVO();
        vo.setId(o.getId());
        vo.setOrderNo(o.getOrderNo());
        vo.setUserId(o.getUserId());
        vo.setProductId(o.getProductId());
        vo.setProductTitle(o.getProductTitle());
        vo.setKind(o.getKind());
        vo.setScoreSpent(o.getScoreSpent());
        vo.setQuantity(o.getQuantity());
        vo.setTicketCodes(o.getTicketCodes());
        vo.setReceiverInfo(o.getReceiverInfo());
        vo.setStatus(o.getStatus());
        vo.setCreateTime(o.getCreateTime());
        vo.setUpdateTime(o.getUpdateTime());
        return vo;
    }

    private MallScoreLedgerVO toLedgerVO(MallScoreLedger l) {
        MallScoreLedgerVO vo = new MallScoreLedgerVO();
        vo.setId(l.getId());
        vo.setUserId(l.getUserId());
        vo.setBizType(l.getBizType());
        vo.setBizNo(l.getBizNo());
        vo.setDelta(l.getDelta());
        vo.setScoreAfter(l.getScoreAfter());
        vo.setRemark(l.getRemark());
        vo.setCreateTime(l.getCreateTime());
        return vo;
    }

    @Transactional(rollbackFor = Exception.class)
    public void shipOrder(Long orderId) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int updated = orderMapper.shipIfPending(orderId, now);
        if (updated != 1) {
            if (orderMapper.selectById(orderId) == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "商城订单不存在");
            }
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "该订单已发货或不可发货");
        }
    }

    private void appendScoreLedger(Long userId, String bizType, String bizNo, long delta, long scoreAfter, String remark, LocalDateTime now) {
        MallScoreLedger ledger = new MallScoreLedger();
        ledger.setUserId(userId);
        ledger.setBizType(bizType);
        ledger.setBizNo(bizNo);
        ledger.setDelta(delta);
        ledger.setScoreAfter(scoreAfter);
        ledger.setRemark(remark);
        ledger.setCreateTime(now);
        scoreLedgerMapper.insert(ledger);
    }

    private PageResult<Map<String, Object>> pageOrdersInternal(PageQuery query, Long userId, Integer kind, boolean withMember) {
        Page<MallOrder> page = orderMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<MallOrder>()
                        .eq(userId != null, MallOrder::getUserId, userId)
                        .eq(kind != null, MallOrder::getKind, kind)
                        .orderByDesc(MallOrder::getId)
        );
        List<MallOrder> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }
        Map<Long, MemberBriefDTO> memberMap = withMember
                ? memberQueryApi.batchGetMembers(records.stream().map(MallOrder::getUserId).toList())
                : Collections.emptyMap();

        List<Map<String, Object>> list = records.stream().map(o -> {
            MemberBriefDTO m = memberMap.get(o.getUserId());
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", o.getId());
            map.put("orderNo", o.getOrderNo());
            map.put("userId", o.getUserId());
            map.put("memberAccount", m != null ? m.getAccount() : null);
            map.put("productId", o.getProductId());
            map.put("productTitle", o.getProductTitle());
            map.put("kind", o.getKind());
            map.put("scoreSpent", o.getScoreSpent());
            map.put("quantity", o.getQuantity());
            map.put("ticketCodes", o.getTicketCodes());
            map.put("receiverInfo", o.getReceiverInfo());
            map.put("status", o.getStatus());
            map.put("createTime", o.getCreateTime());
            return map;
        }).toList();
        return PageResult.of(list, page.getTotal(), page.getCurrent(), page.getSize());
    }

    public Map<String, Object> pagePointsRecords(long page, long size) {
        Long userId = SecurityUtils.getCurrentUserId();
        long safePage = Math.max(page, 1L);
        long safeSize = Math.min(Math.max(size, 1L), 100L);
        Page<MallScoreLedger> pageResult = scoreLedgerMapper.selectPage(
                new Page<>(safePage, safeSize),
                new LambdaQueryWrapper<MallScoreLedger>()
                        .eq(MallScoreLedger::getUserId, userId)
                        .orderByDesc(MallScoreLedger::getId)
        );
        List<MallPointsRecordVO> records = pageResult.getRecords().stream().map(l -> {
            MallPointsRecordVO vo = new MallPointsRecordVO();
            vo.setId(l.getId());
            vo.setChangePoints(l.getDelta());
            vo.setAfterPoints(l.getScoreAfter());
            vo.setBizType(l.getBizType());
            vo.setRemark(l.getRemark());
            vo.setCreatedAt(l.getCreateTime());
            return vo;
        }).toList();
        return Map.of("records", records, "total", pageResult.getTotal());
    }

    public List<MemberAddressVO> listAddresses() {
        Long userId = SecurityUtils.getCurrentUserId();
        return memberAddressMapper.selectList(
                new LambdaQueryWrapper<MemberAddress>()
                        .eq(MemberAddress::getUserId, userId)
                        .orderByDesc(MemberAddress::getIsDefault)
                        .orderByDesc(MemberAddress::getId)
        ).stream().map(this::toAddressVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public MemberAddressVO saveAddress(MemberAddressSaveReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        int isDefault = (req.getIsDefault() != null && req.getIsDefault() == 1) ? 1 : 0;
        if (isDefault == 1) {
            memberAddressMapper.update(
                    null,
                    new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<MemberAddress>()
                            .eq(MemberAddress::getUserId, userId)
                            .set(MemberAddress::getIsDefault, 0)
            );
        }

        if (req.getId() != null && req.getId() > 0) {
            MemberAddress existing = memberAddressMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "收货地址不存在");
            }
            if (!userId.equals(existing.getUserId())) {
                throw new BizException(ErrorCode.FORBIDDEN, "无权修改该收货地址");
            }
            existing.setReceiverName(req.getReceiverName().trim());
            existing.setReceiverPhone(req.getReceiverPhone().trim());
            existing.setDetailAddress(req.getDetailAddress().trim());
            existing.setIsDefault(isDefault);
            memberAddressMapper.updateById(existing);
            return toAddressVO(existing);
        }

        MemberAddress entity = new MemberAddress();
        entity.setUserId(userId);
        entity.setReceiverName(req.getReceiverName().trim());
        entity.setReceiverPhone(req.getReceiverPhone().trim());
        entity.setDetailAddress(req.getDetailAddress().trim());
        entity.setIsDefault(isDefault);
        entity.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        memberAddressMapper.insert(entity);
        return toAddressVO(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteAddress(Long id) {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberAddress existing = memberAddressMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "收货地址不存在");
        }
        if (!userId.equals(existing.getUserId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权删除该收货地址");
        }
        memberAddressMapper.deleteById(id);
    }

    private MemberAddressVO toAddressVO(MemberAddress e) {
        MemberAddressVO vo = new MemberAddressVO();
        vo.setId(e.getId());
        vo.setReceiverName(e.getReceiverName());
        vo.setReceiverPhone(e.getReceiverPhone());
        vo.setDetailAddress(e.getDetailAddress());
        vo.setIsDefault(e.getIsDefault());
        vo.setCreatedAt(e.getCreatedAt());
        return vo;
    }
}
