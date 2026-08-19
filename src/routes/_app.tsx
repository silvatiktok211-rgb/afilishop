import { createFileRoute } from "@tanstack/react-router";
import { Layout } from "@/components/Layout";
import { NativeAndroidPushBridge } from "@/components/NativeAndroidPushBridge";

function AppRoute() {
  return (
    <>
      <NativeAndroidPushBridge />
      <Layout />
    </>
  );
}

export const Route = createFileRoute("/_app")({
  component: AppRoute,
});
