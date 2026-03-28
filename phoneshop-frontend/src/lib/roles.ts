/** Backend role names; SUPERUSER has full admin API access */
export function hasAdminAccess(role: string | undefined): boolean {
  return role === 'ADMIN' || role === 'SUPERUSER';
}
