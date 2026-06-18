export default function DeviceTableSkeleton({ rows = 3 }) {
  return (
    <>
      {Array.from({ length: rows }).map((_, idx) => (
        <tr key={`skeleton-${idx}`}>
          <td><div className="skeleton skeleton-checkbox" /></td>
          <td><div className="skeleton skeleton-text" /></td>
          <td><div className="skeleton skeleton-text" /></td>
          <td><div className="skeleton skeleton-text" /></td>
          <td><div className="skeleton skeleton-text" /></td>
          <td><div className="skeleton skeleton-badge" /></td>
          <td><div className="skeleton skeleton-bar" /></td>
          <td><div className="skeleton skeleton-bar" /></td>
          <td><div className="skeleton skeleton-checkbox" /></td>
        </tr>
      ))}
    </>
  );
}