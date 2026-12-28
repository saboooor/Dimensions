import { expect, test } from 'vite-plus/test';
import {
  BoxGeometry,
  type BufferGeometry,
  Matrix4,
  MeshBasicMaterial,
  Vector3,
} from 'three';
import { portalFaces } from './portalFaces';

// Compare the positions, winding, lighting normals and texture coordinates of both triangles.
function face(geometry: BufferGeometry, offset: number, matrix: Matrix4) {
  const { position, normal, uv } = geometry.attributes;
  const vertices: number[] = [];
  for (let i = offset; i < offset + 6; i++) {
    const index = geometry.getIndex()!.getX(i);
    const point = new Vector3()
      .fromBufferAttribute(position, index)
      .applyMatrix4(matrix);
    const direction = new Vector3()
      .fromBufferAttribute(normal, index)
      .transformDirection(matrix);
    vertices.push(
      ...point.toArray(),
      ...direction.toArray(),
      uv.getX(index),
      uv.getY(index)
    );
  }
  return vertices.map((value) => Math.round(value * 1e6)).join(',');
}

test.each([
  [2, 3],
  [4, 5],
  [7, 4],
  [20, 20],
])(
  'a %i by %i design keeps every visible box face in at most two batches',
  (width, height) => {
    const box = new BoxGeometry();
    const frame = new MeshBasicMaterial();
    const inside = new MeshBasicMaterial();
    const batches = portalFaces(width, height, frame, inside);
    const expected = [[] as string[], [] as string[]];
    const matrix = new Matrix4();
    const inFrame = (x: number, y: number) =>
      x >= 0 &&
      y >= 0 &&
      x < width &&
      y < height &&
      (x === 0 || x === width - 1 || y === 0 || y === height - 1);
    for (let x = 0; x < width; x++) {
      for (let y = 0; y < height; y++) {
        matrix.makeTranslation(x - width / 2 + 0.5, y - height / 2 + 0.5, 0);
        const sides = inFrame(x, y)
          ? [
              inFrame(x + 1, y),
              inFrame(x - 1, y),
              inFrame(x, y + 1),
              inFrame(x, y - 1),
            ]
          : [true, true, true, true];
        for (const [index, group] of box.groups.entries()) {
          if (sides[index]) continue;
          expected[inFrame(x, y) ? 0 : 1].push(face(box, group.start, matrix));
        }
      }
    }
    expect(batches).toHaveLength(2);
    for (const [index, batch] of batches.entries()) {
      expect(batch.material).toBe(index === 0 ? frame : inside);
      expect(batch.visible).toBe(expected[index].length > 0);
      const actual = Array.from({ length: batch.count }, (_, i) => {
        batch.getMatrixAt(i, matrix);
        return face(batch.geometry, 0, matrix);
      });
      expect(actual.sort()).toEqual(expected[index].sort());
      batch.dispose();
    }
    batches[0].geometry.dispose();
    box.dispose();
    frame.dispose();
    inside.dispose();
  }
);
