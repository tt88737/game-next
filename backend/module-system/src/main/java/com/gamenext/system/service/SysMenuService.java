package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.system.dto.SysMenuSaveReq;
import com.gamenext.system.dto.SysMenuVO;
import com.gamenext.system.entity.SysMenu;
import com.gamenext.system.entity.SysRoleMenu;
import com.gamenext.system.mapper.SysMenuMapper;
import com.gamenext.system.mapper.SysRoleMenuMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SysMenuService {

    private final SysMenuMapper sysMenuMapper;
    private final SysRoleMenuMapper sysRoleMenuMapper;

    public List<SysMenuVO> getMenuTree() {
        List<SysMenu> menus = sysMenuMapper.selectList(
                new LambdaQueryWrapper<SysMenu>()
                        .orderByAsc(SysMenu::getSortOrder)
                        .orderByAsc(SysMenu::getId)
        );
        return SysAuthService.buildMenuTree(menus);
    }

    public Long createMenu(SysMenuSaveReq req) {
        long parentId = req.getParentId() == null ? 0L : req.getParentId();
        if (parentId > 0) {
            requireMenu(parentId, "父级菜单不存在");
        }
        SysMenu menu = new SysMenu();
        applyFields(menu, req, parentId);
        menu.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        sysMenuMapper.insert(menu);
        return menu.getId();
    }

    public void updateMenu(Long id, SysMenuSaveReq req) {
        SysMenu menu = requireMenu(id, "菜单不存在");
        long parentId = req.getParentId() == null ? 0L : req.getParentId();
        if (Objects.equals(id, parentId)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "父级菜单不能选择自身");
        }
        if (parentId > 0) {
            requireMenu(parentId, "父级菜单不存在");
            if (isDescendant(id, parentId)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "父级菜单不能选择当前菜单的子级");
            }
        }
        applyFields(menu, req, parentId);
        sysMenuMapper.updateById(menu);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteMenu(Long id) {
        requireMenu(id, "菜单不存在");
        Long childCount = sysMenuMapper.selectCount(
                new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getParentId, id)
        );
        if (childCount != null && childCount > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "存在子菜单，请先删除子菜单");
        }
        sysRoleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getMenuId, id));
        sysMenuMapper.deleteById(id);
    }

    private SysMenu requireMenu(Long id, String msg) {
        SysMenu menu = sysMenuMapper.selectById(id);
        if (menu == null) {
            throw new BizException(ErrorCode.NOT_FOUND, msg);
        }
        return menu;
    }

    private boolean isDescendant(Long ancestorId, Long candidateId) {
        Long cursor = candidateId;
        int guard = 0;
        while (cursor != null && cursor > 0 && guard++ < 50) {
            if (Objects.equals(cursor, ancestorId)) {
                return true;
            }
            SysMenu parent = sysMenuMapper.selectById(cursor);
            cursor = parent == null ? null : parent.getParentId();
        }
        return false;
    }

    private void applyFields(SysMenu menu, SysMenuSaveReq req, long parentId) {
        menu.setParentId(parentId);
        menu.setMenuName(req.getMenuName().trim());
        menu.setPath(req.getPath() == null ? "" : req.getPath().trim());
        menu.setComponent(req.getComponent() == null ? "" : req.getComponent().trim());
        menu.setIcon(req.getIcon() == null ? "" : req.getIcon().trim());
        menu.setPermission(req.getPermission() == null ? "" : req.getPermission().trim());
        menu.setMenuType(req.getMenuType());
        menu.setSortOrder(req.getSortOrder() == null ? 0 : req.getSortOrder());
        menu.setVisible(req.getVisible() == null ? 1 : req.getVisible());
    }
}
