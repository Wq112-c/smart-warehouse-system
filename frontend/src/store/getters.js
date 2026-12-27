import { isManagement } from '@/utils/access'

const getters = {
  permissions: state => state.user.permissions,
  can: state => key => state.user.permissions.includes(key),
  management: state => isManagement(state.user.permissions),
  sidebar: state => state.app.sidebar,
  device: state => state.app.device,
  token: state => state.user.token,
  avatar: state => state.user.avatar,
  name: state => state.user.name
}
export default getters
