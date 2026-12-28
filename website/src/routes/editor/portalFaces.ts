import { InstancedMesh, Matrix4, PlaneGeometry, type Material } from 'three';

// One batch per material, with the same face directions and UVs as BoxGeometry.
export function portalFaces(
  width: number,
  height: number,
  frameMaterial: Material,
  insideMaterial: Material
) {
  const plane = new PlaneGeometry(1, 1);
  const interior = Math.max(0, width - 2) * Math.max(0, height - 2);
  const frame = new InstancedMesh(
    plane,
    frameMaterial,
    (width * height - interior) * 6
  );
  const inside = new InstancedMesh(plane, insideMaterial, interior * 2);
  frame.count = inside.count = 0;
  inside.visible = interior > 0;

  const transform = new Matrix4();
  const isFrame = (x: number, y: number) =>
    x === 0 || x === width - 1 || y === 0 || y === height - 1;
  for (let x = 0; x < width; x++) {
    for (let y = 0; y < height; y++) {
      const cx = x - width / 2 + 0.5;
      const cy = y - height / 2 + 0.5;
      const batch = isFrame(x, y) ? frame : inside;
      batch.setMatrixAt(
        batch.count++,
        transform.identity().setPosition(cx, cy, 0.5)
      );
      batch.setMatrixAt(
        batch.count++,
        transform.makeRotationY(Math.PI).setPosition(cx, cy, -0.5)
      );
      if (batch === inside) continue;

      if (x === width - 1 || !isFrame(x + 1, y))
        frame.setMatrixAt(
          frame.count++,
          transform.makeRotationY(Math.PI / 2).setPosition(cx + 0.5, cy, 0)
        );
      if (x === 0 || !isFrame(x - 1, y))
        frame.setMatrixAt(
          frame.count++,
          transform.makeRotationY(-Math.PI / 2).setPosition(cx - 0.5, cy, 0)
        );
      if (y === height - 1 || !isFrame(x, y + 1))
        frame.setMatrixAt(
          frame.count++,
          transform.makeRotationX(-Math.PI / 2).setPosition(cx, cy + 0.5, 0)
        );
      if (y === 0 || !isFrame(x, y - 1))
        frame.setMatrixAt(
          frame.count++,
          transform.makeRotationX(Math.PI / 2).setPosition(cx, cy - 0.5, 0)
        );
    }
  }
  frame.instanceMatrix.needsUpdate = true;
  inside.instanceMatrix.needsUpdate = true;
  return [frame, inside] as const;
}
