import { expect, test } from 'vite-plus/test';
import { couponForm } from './coupon';

const points = { prefix: ' SPRING- ', reward: '30' };
test('HTML subscription checkboxes and boolean submissions retain their meaning', () => {
  for (const checked of ['on', 'true', true]) {
    expect(
      couponForm.parse({ ...points, isSubscription: checked, reward: '7 days' })
    ).toMatchObject({
      prefix: 'SPRING-',
      isSubscription: true,
      reward: '7 days',
      maxUses: -1,
    });
  }
  for (const unchecked of [undefined, 'false', false]) {
    expect(
      couponForm.parse({ ...points, isSubscription: unchecked }).isSubscription
    ).toBe(false);
  }
});

test('the admin form rejects point values that cannot be credited', () => {
  for (const reward of ['0', '-1', '1.5', '7 days', '9007199254740992']) {
    const result = couponForm.safeParse({ ...points, reward });
    expect(result.success).toBe(false);
    if (!result.success)
      expect(result.error.issues[0].path).toEqual(['reward']);
  }
});

test('coupon limits and expiry dates are usable by the database', () => {
  for (const maxUses of ['0', '-2', '1.5', '']) {
    expect(couponForm.safeParse({ ...points, maxUses }).success).toBe(false);
  }
  for (const expireDate of ['', '0000-00-00', '2028-02-29']) {
    expect(
      couponForm.parse({ ...points, maxUses: '2', expireDate }).maxUses
    ).toBe(2);
  }
  expect(
    couponForm.safeParse({ ...points, expireDate: '2028-02-31' }).success
  ).toBe(false);
});
