import { createFileRoute } from "@tanstack/react-router";
import { FollowList } from "@/components/social/FollowList";

export const Route = createFileRoute("/_app/perfil/$userId/seguindo")({
  component: () => {
    const { userId } = Route.useParams();
    return <FollowList userId={userId} kind="following" />;
  },
});
