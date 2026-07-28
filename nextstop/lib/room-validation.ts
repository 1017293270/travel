import { z } from "zod";

const dateOnly = z
  .string()
  .regex(/^\d{4}-\d{2}-\d{2}$/, "请选择有效日期");

const profileFields = {
  displayName: z
    .string()
    .trim()
    .min(1, "请输入你的名字")
    .max(20, "名字最多 20 个字"),
  departureCity: z
    .string()
    .trim()
    .min(1, "请输入出发城市")
    .max(20, "城市名称最多 20 个字"),
};

export const createRoomSchema = z
  .object({
    name: z
      .string()
      .trim()
      .min(2, "旅行名称至少 2 个字")
      .max(30, "旅行名称最多 30 个字"),
    startDate: dateOnly,
    endDate: dateOnly,
    budget: z.coerce
      .number()
      .int("预算请输入整数")
      .min(300, "人均预算不能低于 ¥300")
      .max(100000, "人均预算不能超过 ¥100000"),
    ...profileFields,
  })
  .superRefine((value, context) => {
    if (value.endDate < value.startDate) {
      context.addIssue({
        code: "custom",
        path: ["endDate"],
        message: "结束日期不能早于出发日期",
      });
    }
  });

export const joinRoomSchema = z.object({
  ...profileFields,
});

export const preferenceSchema = z.object({
  pace: z.enum(["slow", "balanced", "full"], {
    message: "请选择旅行节奏",
  }),
  interests: z
    .array(z.string().trim().min(1))
    .min(1, "至少选择一个兴趣")
    .max(6, "最多选择六个兴趣"),
});

export type CreateRoomInput = z.infer<typeof createRoomSchema>;
export type JoinRoomInput = z.infer<typeof joinRoomSchema>;
export type PreferenceInput = z.infer<typeof preferenceSchema>;
