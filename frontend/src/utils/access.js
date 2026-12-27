export function isManagement(permissions) {
  return ['order:listAll', 'stock:query', 'supplier:add', 'supplier:update', 'supplier:delete',
    'logistics:add', 'logistics:update', 'logistics:delete', 'purchase:audit'].some(key => permissions.includes(key))
}

export function allowed(meta, permissions) {
  if (!meta) return true
  if (meta.portal && meta.portal !== (isManagement(permissions) ? 'admin' : 'client')) return false
  return !meta.permission || permissions.includes(meta.permission)
}

export function homePath(permissions) {
  return isManagement(permissions) ? '/dashboard' : '/client/home'
}
