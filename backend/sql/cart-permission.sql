START TRANSACTION;
INSERT INTO permission(perm_key,perm_name)
SELECT 'cart:manage','管理个人购物车' WHERE NOT EXISTS (SELECT 1 FROM permission WHERE perm_key='cart:manage');
INSERT INTO role_perm(role_id,perm_id)
SELECT r.id,p.id FROM sys_role r JOIN permission p ON p.perm_key='cart:manage'
WHERE r.role_name IN ('管理员','普通用户')
AND NOT EXISTS (SELECT 1 FROM role_perm rp WHERE rp.role_id=r.id AND rp.perm_id=p.id);
COMMIT;