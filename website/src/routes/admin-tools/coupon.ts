import { z } from '@qwik.dev/router';

export const couponForm = z
  .object({
    prefix: z
      .string()
      .trim()
      .min(1, 'Prefix is required')
      .max(10, 'Prefix is too long'),
    // An unchecked HTML checkbox is absent. Never treat the string "false" as truthy.
    isSubscription: z
      .union([z.boolean(), z.enum(['on', 'true', 'false'])])
      .default(false)
      .transform(
        (value) => value === true || value === 'on' || value === 'true'
      ),
    reward: z.string().trim().min(1, 'Reward (value/period) is required'),
    maxUses: z.coerce
      .number()
      .int()
      .safe()
      .refine(
        (uses) => uses === -1 || uses > 0,
        'Enter a positive use count or -1 for unlimited uses'
      )
      .default(-1),
    expireDate: z
      .union([z.literal(''), z.literal('0000-00-00'), z.string().date()])
      .default(''),
  })
  .refine(
    ({ isSubscription, reward }) =>
      isSubscription ||
      (/^\d+$/.test(reward) &&
        Number.isSafeInteger(Number(reward)) &&
        Number(reward) > 0),
    { path: ['reward'], message: 'Enter a positive whole number of points' }
  );
