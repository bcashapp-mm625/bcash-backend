// Draft policy only. NOT wired to live routes. Await owner-approved migration.
// Legacy history deliberately remains account-wide; no false session grandfathering.
function canAccess({protectedMode, legacyHistory, validSession, installation, sourceInstallation, approved, operation}) {
  if (!validSession) return false;
  if (!protectedMode) return true;
  if (legacyHistory) return operation === 'read';
  if (!installation) return false;
  if (sourceInstallation === installation) return true;
  return operation === 'read' && approved === true;
}
module.exports={canAccess};
