import { createFileRoute } from "@tanstack/react-router";
import { FollowList } from "@/components/social/FollowList";

export const Route = createFileRoute("/_app/perfil/$userId/seguidores")({
  component: () => {
    const { userId } = Route.useParams();
    return <FollowList userId={userId} kind="followers" />;
  },
});
