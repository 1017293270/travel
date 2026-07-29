export const MAX_AVATAR_BYTES = 2 * 1024 * 1024;

export const ACCEPTED_AVATAR_TYPES = [
  "image/jpeg",
  "image/png",
] as const;

export interface AvatarCropTransform {
  zoom: number;
  offsetX: number;
  offsetY: number;
  rotation: 0 | 90 | 180 | 270;
}

export type AvatarFileValidation =
  | { ok: true }
  | { ok: false; message: string };

export const DEFAULT_AVATAR_CROP: AvatarCropTransform = {
  zoom: 1,
  offsetX: 0,
  offsetY: 0,
  rotation: 0,
};

export function validateAvatarFile(
  file: Pick<File, "size" | "type">,
): AvatarFileValidation {
  if (
    !ACCEPTED_AVATAR_TYPES.includes(
      file.type.toLowerCase() as (typeof ACCEPTED_AVATAR_TYPES)[number],
    )
  ) {
    return {
      ok: false,
      message: "请选择 JPEG 或 PNG 图片。",
    };
  }
  if (file.size <= 0) {
    return { ok: false, message: "这张图片似乎是空文件，请重新选择。" };
  }
  if (file.size > MAX_AVATAR_BYTES) {
    return { ok: false, message: "图片不能超过 2 MB。" };
  }
  return { ok: true };
}

export function normalizeAvatarCrop(
  crop: AvatarCropTransform,
): AvatarCropTransform {
  return {
    zoom: clamp(crop.zoom, 1, 3),
    offsetX: clamp(crop.offsetX, -100, 100),
    offsetY: clamp(crop.offsetY, -100, 100),
    rotation: [0, 90, 180, 270].includes(crop.rotation)
      ? crop.rotation
      : 0,
  };
}

export async function buildAvatarFormData(
  file: File,
  crop: AvatarCropTransform,
): Promise<FormData> {
  const rendered = await renderAvatarBlob(file, crop);
  const body = new FormData();
  body.append("file", rendered, "avatar.jpg");
  body.append("crop", JSON.stringify(DEFAULT_AVATAR_CROP));
  return body;
}

export function avatarInitials(displayName: string): string {
  const name = displayName.trim();
  if (!name) return "?";
  return /^[\x20-\x7e]/.test(name) ? name.slice(0, 2).toUpperCase() : name[0];
}

function clamp(value: number, minimum: number, maximum: number) {
  if (!Number.isFinite(value)) return minimum;
  return Math.min(maximum, Math.max(minimum, value));
}

async function renderAvatarBlob(
  file: File,
  crop: AvatarCropTransform,
  size = 512,
): Promise<Blob> {
  const image = await loadImage(file);
  const canvas = document.createElement("canvas");
  canvas.width = size;
  canvas.height = size;
  const context = canvas.getContext("2d");
  if (!context) throw new Error("当前浏览器无法处理图片，请换一张照片重试。");

  const normalized = normalizeAvatarCrop(crop);
  const coverScale = Math.max(size / image.width, size / image.height);
  const offsetScale = size / 400;
  context.fillStyle = "#FAFAF8";
  context.fillRect(0, 0, size, size);
  context.translate(
    size / 2 + normalized.offsetX * offsetScale,
    size / 2 + normalized.offsetY * offsetScale,
  );
  context.rotate((normalized.rotation * Math.PI) / 180);
  context.scale(
    coverScale * normalized.zoom,
    coverScale * normalized.zoom,
  );
  context.drawImage(image.source, -image.width / 2, -image.height / 2);
  image.dispose();

  const blob = await new Promise<Blob | null>((resolve) =>
    canvas.toBlob(resolve, "image/jpeg", 0.9),
  );
  if (!blob) throw new Error("裁剪后的图片生成失败，请重新选择。");
  return blob;
}

async function loadImage(file: File): Promise<{
  source: CanvasImageSource;
  width: number;
  height: number;
  dispose: () => void;
}> {
  if (typeof createImageBitmap === "function") {
    const bitmap = await createImageBitmap(file);
    return {
      source: bitmap,
      width: bitmap.width,
      height: bitmap.height,
      dispose: () => bitmap.close(),
    };
  }

  const url = URL.createObjectURL(file);
  const image = new Image();
  image.decoding = "async";
  image.src = url;
  try {
    await image.decode();
  } catch (error) {
    URL.revokeObjectURL(url);
    throw error;
  }
  return {
    source: image,
    width: image.naturalWidth,
    height: image.naturalHeight,
    dispose: () => URL.revokeObjectURL(url),
  };
}

if (false) {
  const file = null as unknown as File;
  const validation: AvatarFileValidation = validateAvatarFile(file);
  const crop: AvatarCropTransform = normalizeAvatarCrop(DEFAULT_AVATAR_CROP);
  const body: Promise<FormData> = buildAvatarFormData(file, crop);
  void validation;
  void body;
}
