import { randomUUID } from "node:crypto";
import { S3Client, GetObjectCommand, PutObjectCommand } from "@aws-sdk/client-s3";
import { getSignedUrl } from "@aws-sdk/s3-request-presigner";
import { required } from "@/lib/srv/native-commerce.server";

function r2() {
  return new S3Client({
    region: "auto",
    endpoint: required("R2_ENDPOINT"),
    credentials: {
      accessKeyId: required("R2_ACCESS_KEY_ID"),
      secretAccessKey: required("R2_SECRET_ACCESS_KEY"),
    },
  });
}

const types: Record<string, string> = {
  "image/png": "png", "image/jpeg": "jpg", "image/webp": "webp", "image/gif": "gif", "video/mp4": "mp4",
};

export async function signUpload(userId: string, contentType: string) {
  const extension = types[contentType];
  if (!extension) throw new Error("Unsupported media type");
  const key = `uploads/${userId}/${randomUUID()}.${extension}`;
  const url = await getSignedUrl(r2(), new PutObjectCommand({
    Bucket: required("R2_BUCKET_NAME"), Key: key, ContentType: contentType,
  }), { expiresIn: 300 });
  const publicBase = new URL(required("R2_PUBLIC_BASE_URL"));
  if (publicBase.protocol !== "https:") throw new Error("R2_PUBLIC_BASE_URL must use HTTPS");
  return { key, uploadUrl: url, publicUrl: new URL(key, `${publicBase.toString().replace(/\/$/, "")}/`).toString(),
    contentType, expiresIn: 300 };
}

export async function signDownload(userId: string, key: string) {
  if (!key.startsWith(`uploads/${userId}/`) || !/^uploads\/[0-9a-f-]{36}\/[0-9a-f-]{36}\.(png|jpg|webp|gif|mp4)$/.test(key))
    throw new Error("Invalid object key");
  const url = await getSignedUrl(r2(), new GetObjectCommand({
    Bucket: required("R2_BUCKET_NAME"), Key: key,
  }), { expiresIn: 300 });
  return { downloadUrl: url, expiresIn: 300 };
}
