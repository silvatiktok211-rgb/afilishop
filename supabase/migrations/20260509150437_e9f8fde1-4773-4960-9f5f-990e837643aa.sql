ALTER TABLE public.notifications ADD COLUMN link TEXT;

-- Garantir que as notificações possam ser excluídas pelo usuário dono
CREATE POLICY "Users can delete their own notifications" 
ON public.notifications 
FOR DELETE 
USING (auth.uid() = user_id);

-- Permitir que admins excluam qualquer notificação
CREATE POLICY "Admins can delete any notification" 
ON public.notifications 
FOR DELETE 
USING (
  EXISTS (
    SELECT 1 FROM public.user_roles 
    WHERE user_id = auth.uid() AND role = 'admin'
  )
);
