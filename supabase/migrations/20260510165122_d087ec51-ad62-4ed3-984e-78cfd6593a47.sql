-- Table for fixed slots on the home page (yellow area)
CREATE TABLE IF NOT EXISTS public.home_slots (
    id UUID NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    slot_type TEXT NOT NULL CHECK (slot_type IN ('image', 'video')),
    media_url TEXT NOT NULL,
    title TEXT,
    link_url TEXT,
    sort_order INTEGER DEFAULT 0,
    is_active BOOLEAN DEFAULT true,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT now()
);

-- Enable RLS
ALTER TABLE public.home_slots ENABLE ROW LEVEL SECURITY;

-- Policies
CREATE POLICY "Public can view active home slots" 
ON public.home_slots FOR SELECT 
USING (is_active = true);

CREATE POLICY "Admins can manage home slots" 
ON public.home_slots FOR ALL 
USING (
    EXISTS (
        SELECT 1 FROM user_roles 
        WHERE user_id = auth.uid() AND role = 'admin'
    )
);

-- Trigger for updated_at
CREATE TRIGGER update_home_slots_updated_at
BEFORE UPDATE ON public.home_slots
FOR EACH ROW EXECUTE FUNCTION update_updated_at_column();
